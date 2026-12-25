package cn.linli.workorder;

import cn.linli.auth.AuthenticatedUser;
import cn.linli.common.ApiException;
import cn.linli.workorder.TrainingSample.*;
import cn.linli.workorder.WorkOrderDtos.Order;
import cn.linli.workorder.matching.HandlingPlanMatcher;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.regex.Pattern;

import static cn.linli.common.DatabaseValues.pageOffset;
import static cn.linli.workorder.TrainingSample.State.*;

@Service
public class TrainingSampleService {
    private static final Pattern CONTACT = Pattern.compile(
        "(?i)[\\w.+-]+@[\\w.-]+\\.[a-z]+|\\d{17}[\\dx]|(?:\\+?86[ -]?)?1[3-9](?:[ -]?\\d){9}|0\\d{2,3}[ -]?\\d{7,8}");
    public record SampleRevoked(String orderId) {}

    private final TrainingSampleMapper samples;
    private final ApplicationEventPublisher events;
    private final HandlingPlanMatcher matcher;

    public TrainingSampleService(TrainingSampleMapper samples, HandlingPlanMatcher matcher,
                                 ApplicationEventPublisher events) {
        this.events = events;
        this.samples = samples;
        this.matcher = matcher;
    }

    // 归一化后相同的标题、地点和描述归为一组，原始诉求仍由工单表保存。
    static String eventGroup(String title, String location, String description) {
        String key = Normalizer.normalize(String.join("\u001f", title, location, description), Normalizer.Form.NFKC)
            .replaceAll("[\\p{Z}\\t\\r\\n]+", "");
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    void register(String id, String title, String location, String description) {
        samples.register(id, eventGroup(title, location, description), PENDING_COMPLETION);
    }

    // 记录派单时的排序，后续查询或模型更新都不会改写这份快照。
    void assigned(Order order) {
        register(order.id(), order.title(), order.location(), order.description());
        HandlingPlanMatcher.Prediction prediction;
        try {
            prediction = matcher.predict(order.title(), order.description());
        } catch (ApiException ex) {
            if (!"MATCHING_UNAVAILABLE".equals(ex.code())) { throw ex; }
            // 编码失败不阻断派单。缺失快照的反馈不统计命中名次。
            return;
        }
        var result = prediction.result();
        var codes = result.suggestions().stream().map(HandlingPlanMatcher.Suggestion::code).toList();
        samples.snapshot(order.id(), prediction.version(), codes, result.compensationPercent());
    }

    void finished(Order order, boolean rejected) {
        register(order.id(), order.title(), order.location(), order.description());
        if (samples.finish(order.id(), rejected ? EXCLUDED : PENDING_FEEDBACK, rejected ? "工单已驳回" : null) != 1) {
            throw conflict("工单与样本状态不一致");
        }
    }

    public TrainingSample find(String id) {
        TrainingSample sample = samples.find(id);
        if (sample == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SAMPLE_NOT_FOUND", "训练样本不存在");
        }
        return sample;
    }

    @Transactional(readOnly = true)
    public Page list(State status, int page, int size) {
        long offset = pageOffset(page, size, "page须大于0，size须在1至50之间");
        return new Page(samples.list(status, size, offset), samples.count(status), page, size);
    }

    @Transactional(readOnly = true)
    public Examples examples(int page, int size) {
        long offset = pageOffset(page, size, "page须大于0，size须在1至50之间");
        return new Examples(samples.examples(size, offset), samples.count(APPROVED), page, size);
    }

    TrainingSample feedback(Order order, long staff, Feedback request) {
        if (order.status() != WorkOrderDtos.Status.COMPLETED) {
            throw conflict("工单办结后才能反馈实际处置方案");
        }
        String plan = clean(request.planCode());
        String proposal = clean(request.proposedPlan());
        if ((plan == null) == (proposal == null)) {
            throw invalid("请选择已有方案或填写新方案说明，两项只能填一项");
        }
        if (plan != null) { requirePlan(plan); }
        if (proposal != null) {
            proposal = checkedText(proposal, 300, "新方案说明");
        }
        if (samples.feedback(order.id(), request.version(), staff, plan, proposal) != 1) {
            throw conflict("样本不在待反馈状态或版本已更新，请刷新");
        }
        return find(order.id());
    }

    @Transactional
    public TrainingSample review(AuthenticatedUser user, String id, Review request) {
        TrainingSample sample = find(id);
        if (sample.version() != request.version()) { throw conflict("样本已更新，请刷新"); }
        State state = nextState(sample.status(), request.action());
        String note = clean(request.note());
        String group = sample.eventGroup();
        String plan = null;
        String text = null;
        if (state == APPROVED) {
            plan = clean(request.planCode());
            requirePlan(plan);
            String input = clean(request.trainingText());
            if (input == null) { throw invalid("请提交已核对、去除个人信息的诉求文本"); }
            text = checkedText(input, 2101, "诉求");
        } else if (note == null) {
            throw invalid("请填写审核原因");
        }
        if (request.duplicateOf() != null) {
            String other = request.duplicateOf().toString();
            if (state != EXCLUDED || id.equals(other)) { throw invalid("标记重复时须指定另一张已通过的工单"); }
            TrainingSample original = find(other);
            if (original.status() != APPROVED) { throw invalid("关联样本须已通过审核"); }
            group = original.eventGroup();
        }
        try {
            if (samples.review(id, sample.version(), user.id(), sample.status(), state, plan, text, group, note) != 1) {
                throw conflict("样本已更新，请刷新");
            }
        } catch (DuplicateKeyException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_EVENT", "同一事件已有通过审核的样本");
        }
        if (state == REVOKED) { events.publishEvent(new SampleRevoked(id)); }
        return find(id);
    }

    static State nextState(State current, Action action) {
        if (current == PENDING_REVIEW) {
            return switch (action) {
                case APPROVE -> APPROVED;
                case RETURN -> PENDING_FEEDBACK;
                case EXCLUDE -> EXCLUDED;
                case REVOKE -> throw conflict("只有已通过的样本可以撤销");
            };
        }
        if (current == APPROVED && action == Action.REVOKE) { return REVOKED; }
        if (current == REVOKED && action == Action.RETURN) { return PENDING_FEEDBACK; }
        throw conflict("当前样本状态不允许此操作");
    }

    private static String checkedText(String input, int limit, String field) {
        String value = redact(input);
        if (value.length() > limit || value.replace("[已隐去]", "").isBlank()) {
            throw invalid("脱敏后的" + field + "不能为空或超过" + limit + "字");
        }
        return value;
    }

    static String redact(String text) {
        return CONTACT.matcher(Normalizer.normalize(text, Normalizer.Form.NFKC)).replaceAll("[已隐去]");
    }

    private void requirePlan(String plan) {
        if (plan == null || !matcher.plans().containsKey(plan)) { throw invalid("请选择方案库中的有效方案"); }
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SAMPLE", message);
    }

    private static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, "SAMPLE_CONFLICT", message);
    }
}
