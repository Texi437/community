package cn.linli.workorder.matching;

import cn.linli.common.ApiException;
import cn.linli.workorder.TrainingSampleService.SampleRevoked;
import cn.linli.workorder.matching.CaseCorpus.Sample;
import cn.linli.workorder.matching.HandlingPlanMatcher.Model;
import cn.linli.workorder.matching.ModelStore.*;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.*;

@Service
class ModelLifecycle {
    record Status(String activeVersion, String baselineVersion, int approved, int indexed,
                  int reserved, int sinceTraining, int indexBatch, int trainBatch, String cron,
                  String nextAction, List<Run> history) {}
    record Outcome(String action, String activeVersion, ModelEvaluation.Report evaluation) {}

    private final ModelStore store;
    private final HandlingPlanMatcher matcher;
    private final CaseCorpus corpus;
    private final GateTrainer trainer;
    private final ModelEvaluation evaluation;
    private final int indexBatch;
    private final int trainBatch;
    private final String cron;
    private Snapshot state;

    ModelLifecycle(ModelStore store, HandlingPlanMatcher matcher, CaseCorpus corpus, GateTrainer trainer,
                   ModelEvaluation evaluation, @Value("${linli.matching.index-batch}") int indexBatch,
                   @Value("${linli.matching.train-batch}") int trainBatch,
                   @Value("${linli.matching.cron}") String cron) {
        if (indexBatch < 5 || trainBatch < indexBatch) {
            throw new IllegalArgumentException("索引批量至少为5，训练批量不能小于索引批量");
        }
        this.store = store;
        this.matcher = matcher;
        this.corpus = corpus;
        this.trainer = trainer;
        this.evaluation = evaluation;
        this.indexBatch = indexBatch;
        this.trainBatch = trainBatch;
        this.cron = cron;
    }

    private Snapshot baseline() {
        return new Snapshot(List.of(), List.of(), 0, matcher.baseline().gate());
    }

    @PostConstruct
    void restore() {
        state = baseline();
        store.saved(null).ifPresent(saved -> {
            var approved = approvedByKey();
            if (!saved.snapshot().valid(approved.keySet())) {
                invalidate(saved.version(), approved.keySet());
                return;
            }
            state = saved.snapshot();
            matcher.activate(load(saved.version(), state, approved));
        });
    }

    @Scheduled(cron = "${linli.matching.cron}", zone = "Asia/Shanghai")
    void scheduled() {
        update(false, null);
    }

    synchronized Status status() {
        var keys = store.approvedKeys();
        return new Status(matcher.active().version(), HandlingPlanMatcher.VERSION, keys.size(),
            state.indexed().size(), state.held().size(), keys.size() - state.lastFitCount(),
            indexBatch, trainBatch, cron, decide(keys), store.history(20));
    }

    private String decide(Set<String> keys) {
        if (!state.valid(keys)) { return "INVALIDATE"; }
        if (keys.size() - Math.max(state.size(), store.lastCheckedCount()) < indexBatch) {
            return "WAITING";
        }
        return keys.size() - state.lastFitCount() >= trainBatch ? "TRAIN" : "INDEX";
    }

    synchronized Outcome update(boolean trainOnly, Long operator) {
        var keys = store.approvedKeys();
        var action = decide(keys);
        Model active = matcher.active();
        if (action.equals("INVALIDATE")) { return invalidate(active.version(), keys); }
        if (action.equals("WAITING") || trainOnly && !action.equals("TRAIN")) {
            return new Outcome("WAITING", active.version(), null);
        }

        var approved = approvedByKey();
        if (!approved.keySet().equals(keys)) { throw conflict("审核样本已变化，请重新检查"); }

        // 按审核顺序从新增事件中留出最近的五分之一，累计到下一次重训。
        var previous = new HashSet<>(state.indexed());
        previous.addAll(state.held());
        var fresh = keys.stream().filter(key -> !previous.contains(key)).toList();
        var validation = new LinkedHashSet<String>();
        if (state.size() > state.lastFitCount()) { validation.addAll(state.held()); }
        validation.addAll(fresh.subList(fresh.size() - (fresh.size() + 4) / 5, fresh.size()));
        var indexed = keys.stream().filter(key -> !validation.contains(key)).toList();
        Map<String, Sample> encoded = new LinkedHashMap<>();
        approved.forEach((key, row) -> encoded.put(key, encode(row)));
        var bank = corpus.withOriginal(indexed.stream().map(encoded::get).toList());
        var oldBank = corpus.withOriginal(state.indexed().stream().map(encoded::get).toList());
        boolean retrain = action.equals("TRAIN");
        var gate = retrain ? trainer.train(bank) : state.gate();
        String version = UUID.randomUUID().toString();
        Model candidate = new Model(version, CaseCorpus.build(bank), gate);
        var report = evaluation.compare(active, oldBank, candidate, bank,
            validation.stream().map(encoded::get).toList());
        Snapshot next = new Snapshot(indexed, List.copyOf(validation),
            retrain ? keys.size() : state.lastFitCount(), gate);
        store.recordRun(version, active.version(), action, ModelStore.fingerprint(keys),
            report, report.passes() ? next : null, operator);
        if (!report.passes()) { return new Outcome("REJECTED", active.version(), report); }
        state = next;
        matcher.activate(candidate);
        return new Outcome(action, version, report);
    }

    synchronized Outcome rollback(String target, long operator) {
        String current = matcher.active().version();
        if (current.equals(target)) { throw conflict("目标版本已在使用"); }
        Snapshot snapshot = HandlingPlanMatcher.VERSION.equals(target) ? baseline() :
            store.saved(target).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                "VERSION_NOT_FOUND", "找不到已通过验证的版本")).snapshot();
        var approved = approvedByKey();
        if (!snapshot.valid(approved.keySet())) { throw conflict("该版本包含已撤销或重新审核的样本"); }
        Model model = load(target, snapshot, approved);
        store.recordRun(target, current, "ROLLBACK", ModelStore.fingerprint(approved.keySet()), null, snapshot, operator);
        state = snapshot;
        matcher.activate(model);
        return new Outcome("ROLLBACK", target, null);
    }

    @TransactionalEventListener
    public synchronized void onRevoked(SampleRevoked event) {
        var keys = store.approvedKeys();
        if (!state.valid(keys)) { invalidate(matcher.active().version(), keys); }
    }

    // 撤销生效后停用受影响的版本，训练只由批处理触发。
    private Outcome invalidate(String previous, Set<String> keys) {
        state = baseline();
        matcher.activate(matcher.baseline());
        store.recordRun(HandlingPlanMatcher.VERSION, previous, "INVALIDATE",
            ModelStore.fingerprint(keys), null, state, null);
        return new Outcome("INVALIDATE", HandlingPlanMatcher.VERSION, null);
    }

    private Model load(String version, Snapshot snapshot, Map<String, Approved> approved) {
        if (version.equals(HandlingPlanMatcher.VERSION)) { return matcher.baseline(); }
        var extra = snapshot.indexed().stream().map(key -> encode(approved.get(key))).toList();
        return new Model(version, CaseCorpus.build(corpus.withOriginal(extra)), snapshot.gate());
    }

    private Map<String, Approved> approvedByKey() {
        Map<String, Approved> approved = new LinkedHashMap<>();
        for (Approved row : store.approved()) { approved.put(row.key(), row); }
        return approved;
    }

    private Sample encode(Approved row) {
        return corpus.sample(row.group(), row.plan(), row.text());
    }

    private static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, "MODEL_CONFLICT", message);
    }
}
