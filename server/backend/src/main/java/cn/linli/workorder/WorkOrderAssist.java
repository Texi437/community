package cn.linli.workorder;

import cn.linli.common.ApiException;
import cn.linli.workorder.WorkOrderDtos.Category;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/work-orders/assist")
class WorkOrderAssist {
    record Input(@Size(max = MAX_DESCRIPTION) String text, @Size(max = MAX_DESCRIPTION) String speech) {}
    record Choice(String value, String source) {}
    record Field(String key, List<Choice> choices) {}
    record Preview(List<Field> fields, String notice) {}

    private static final int MAX_DESCRIPTION = 2000;
    private static final Duration INFERENCE_TIMEOUT = Duration.ofSeconds(58);
    private final LocalVision vision;

    WorkOrderAssist(LocalVision vision) {
        this.vision = vision;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    Preview suggest(@Valid @RequestBody Input data) {
        return suggest(data, List.of());
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    Preview suggest(@Valid @RequestPart("data") Input data,
                    @RequestPart("images") List<MultipartFile> images) {
        String text = Objects.toString(data.text(), "").strip();
        String speech = Objects.toString(data.speech(), "").strip();
        if (images.size() > 3 || String.join("\n", text, speech).strip().length() > MAX_DESCRIPTION)
            throw invalid("最多选择 3 张图片，文字和口述合计请控制在 2000 字以内");
        if (images.isEmpty() && text.isEmpty() && speech.isEmpty()) throw invalid("请提供问题描述、口述或照片");
        var pictures = images.stream().map(ImageStorage::normalize).toList();
        var draft = new Draft();
        // 文字、口述和全部照片共用一次请求的等待时间。
        long deadline = System.nanoTime() + INFERENCE_TIMEOUT.toNanos();
        if (!text.isEmpty()) inspect(draft, "文字", text, null, deadline);
        if (!speech.isEmpty()) inspect(draft, "口述", speech, null, deadline);
        for (int i = 0; i < pictures.size(); i++) {
            inspect(draft, "照片 " + (i + 1), "", pictures.get(i).bytes(), deadline);
        }
        return draft.preview();
    }

    // 分来源提取，避免模型在看到口述后把照片中的楼层改成口述值。
    private void inspect(Draft draft, String source, String text, byte[] image, long deadline) {
        var remaining = Duration.ofNanos(deadline - System.nanoTime());
        if (remaining.toMillis() > 0) {
            try {
                draft.add(source, text, vision.read(text, image, remaining));
            } catch (IOException unavailable) {
                draft.fallback(source, text);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "INTERRUPTED", "识别中断，请重试");
            }
        } else {
            draft.fallback(source, text);
        }
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", message);
    }

    private static final Pattern ADDRESS = Pattern.compile(
        "([0-9]{1,4}|[零一二两三四五六七八九十]{1,3})\\s*(号\\s*楼|栋|幢|单元|楼|层|[Ff]|室)");
    private static final Pattern PLACE = Pattern.compile("东门|西门|南门|北门|消防通道|小区门口|地下车库|停车场|电梯口|垃圾站|活动室|楼道|走廊");
    private static final Set<String> CATEGORIES = Arrays.stream(Category.values())
        .map(Category::name).collect(Collectors.toUnmodifiableSet());

    private static final class Draft {
        final Map<String, Map<String, String>> values = new LinkedHashMap<>();
        final List<String> unread = new ArrayList<>();
        final Map<String, String> descriptions = new LinkedHashMap<>();

        void fallback(String source, String text) {
            unread.add(source);
            if (!text.isEmpty()) add(source, text, null);
        }

        void add(String source, String text, LocalVision.Finding finding) {
            String place = finding == null ? "" : finding.place();
            addLocation(source, text, place);
            String detail = text.isEmpty() ? photoDetail(finding) : text;
            if (detail.isBlank()) return;

            descriptions.put(source, detail);
            String basis = source + " · " + detail;
            String title = finding == null ? "" : finding.title();
            String category = finding == null ? "" : finding.category();
            offer("title", title.isBlank() ? shortTitle(detail) : title, basis);
            offer("category", CATEGORIES.contains(category) ? category : categoryFor(detail), basis);
        }

        private static String photoDetail(LocalVision.Finding finding) {
            // 只有楼层标牌的照片可以定位，不能据此生成故障描述。
            if (finding == null || finding.place().equals(finding.title())) return "";
            String detail = finding.observation();
            return detail.matches("(无|未见|没有|未发现)(明显|可见)?(异常|故障|问题)?[。.]?") ? "" : detail;
        }

        private void addLocation(String source, String text, String place) {
            String address = text.isEmpty() ? place : text;
            String evidence = source + " · " + address;
            var tokens = ADDRESS.matcher(address);
            boolean numbered = false;
            while (tokens.find()) {
                numbered = true;
                String number = number(tokens.group(1));
                String part = part(tokens.group(2));
                offer(part, number + part, source + " · " + tokens.group());
            }
            var landmark = PLACE.matcher(address);
            if (landmark.find()) offer("地点", landmark.group(), evidence);
            else if (!numbered && !place.isBlank() && !place.matches("楼上|楼下|附近|这里|那边|未知")
                && (text.isEmpty() || text.contains(place)))
                offer("地点", place, evidence);
        }

        private static String shortTitle(String detail) {
            if (detail.matches("(?s).*灯.*(不亮|坏了|故障).*")) return "照明故障";
            int length = Math.min(30, detail.codePointCount(0, detail.length()));
            return detail.substring(0, detail.offsetByCodePoints(0, length));
        }

        private void offer(String key, String value, String source) {
            if (value.isBlank()) return;
            values.computeIfAbsent(key, ignored -> new LinkedHashMap<>())
                .merge(value, source, (a, b) -> a.equals(b) ? a : a + "\n" + b);
        }

        private boolean conflict(String part) {
            return values.containsKey(part) && values.get(part).size() > 1;
        }

        private static String part(String unit) {
            return switch (unit) {
                case "单元", "室" -> unit;
                case "楼", "层", "F", "f" -> "层";
                default -> "号楼";
            };
        }

        private String withoutConflicts(String original) {
            String detail = ADDRESS.matcher(original).replaceAll(match ->
                conflict(part(match.group(2))) ? "" : Matcher.quoteReplacement(match.group()));
            if (conflict("地点")) {
                for (String place : values.get("地点").keySet()) detail = detail.replace(place, "");
            }
            return detail.strip();
        }

        Preview preview() {
            // 有争议的位置由居民在地点栏确认，标题和描述中不预选楼层。
            var titles = values.remove("title");
            if (titles != null) titles.forEach((title, source) -> offer("title", withoutConflicts(title), source));
            String description = descriptions.values().stream()
                .map(this::withoutConflicts).filter(detail -> !detail.isBlank())
                .distinct().collect(Collectors.joining("\n"));
            if (description.length() <= MAX_DESCRIPTION) offer("description", description, String.join("、", descriptions.keySet()));
            List<Field> fields = new ArrayList<>();
            for (String key : List.of("title", "category", "号楼", "单元", "层", "室", "地点", "description")) {
                var options = values.get(key);
                if (options != null) fields.add(new Field(key, options.entrySet().stream()
                    .map(e -> new Choice(e.getKey(), e.getValue())).toList()));
            }
            String notice = unread.isEmpty() ? "" : "本机模型未能识别" + String.join("、", unread)
                + "。文字和口述按关键词整理，请核对。";
            if (description.length() > MAX_DESCRIPTION) notice += "合并描述超过 2000 字，请手动精简。";
            return new Preview(fields, notice);
        }
    }

    // “十二楼”和“12F”应合并；不同楼层保留各自的原文依据。
    private static String number(String raw) {
        if (Character.isDigit(raw.charAt(0))) return Integer.toString(Integer.parseInt(raw));
        String digits = "零一二三四五六七八九";
        raw = raw.replace('两', '二');
        int ten = raw.indexOf('十');
        if (ten < 0) return raw.length() == 1 ? String.valueOf(digits.indexOf(raw)) : raw;
        int tens = ten == 0 ? 1 : digits.indexOf(raw.charAt(0));
        int ones = ten == raw.length() - 1 ? 0 : digits.indexOf(raw.charAt(ten + 1));
        return String.valueOf(tens * 10 + ones);
    }

    private static String categoryFor(String text) {
        if (text.matches("(?s).*(噪[声音]|扰民|吵闹).*")) return "NOISE";
        if (text.matches("(?s).*(消防|隐患|燃气|电线裸露).*")) return "SECURITY";
        if (text.matches("(?s).*(垃圾|卫生|脏乱|异味).*")) return "ENVIRONMENT";
        if (text.matches("(?s).*(灯|电梯|漏水|维修|破损|故障).*")) return "FACILITY";
        return "";
    }
}
