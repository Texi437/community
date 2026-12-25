package cn.linli.workorder.matching;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.regex.Pattern;

record PlanIndex(List<Document> documents) {
    private static final Pattern WORD = Pattern.compile("[\\u3400-\\u9fff]+|[a-z0-9]+");

    record Document(String plan, Map<String, Double> terms, float[] vector, Map<String, Set<String>> tags) {
        double similarity(float[] query) {
            double dot = 0;
            for (int i = 0; i < query.length; i++) {
                dot += vector[i] * query[i];
            }
            return dot;
        }

        double overlap(Map<String, Set<String>> query) {
            double sum = 0;
            int dimensions = 0;
            for (var field : query.entrySet()) {
                // 原始案例用空集合表示未提及的要素，和新工单缺少该字段时一样跳过。
                Set<String> expected = field.getValue();
                if (expected.isEmpty()) { continue; }
                dimensions++;
                Set<String> actual = tags.getOrDefault(field.getKey(), Set.of());
                long common = expected.stream().filter(actual::contains).count();
                sum += (double) common / (expected.size() + actual.size() - common);
            }
            return dimensions == 0 ? 0 : sum / dimensions;
        }
    }

    record Ranking(Map<String, Double> ranks, Map<String, Double> lexical, Map<String, Double> semantic) {
        boolean agree() {
            return !lexical.isEmpty() && lexical.keySet().iterator().next().equals(semantic.keySet().iterator().next());
        }

        static double lead(Map<String, Double> channel, String plan) {
            double rival = channel.entrySet().stream().filter(e -> !e.getKey().equals(plan))
                .mapToDouble(Map.Entry::getValue).findFirst().orElse(0);
            return channel.getOrDefault(plan, 0.0) - rival;
        }
    }

    static List<String> terms(String text) {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
        List<String> result = new ArrayList<>();
        var matcher = WORD.matcher(text.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String word = matcher.group();
            // 中文按相邻两字切分，连续的英文和数字保留为一个词。
            int width = word.charAt(0) >= '\u3400' ? Math.min(2, word.length()) : word.length();
            for (int i = 0; i <= word.length() - width; i++) {
                byte[] token = word.substring(i, i + width).getBytes(StandardCharsets.UTF_8);
                result.add(HexFormat.of().formatHex(digest.digest(token)));
            }
        }
        return result;
    }

    Ranking search(List<String> terms, float[] vector) {
        // 每个词的 BM25 得分已在导出索引时算好，重复出现的查询词仍逐次计分。
        var lexical = bestPerPlan(doc -> {
            double total = 0;
            for (String term : terms) { total += doc.terms.getOrDefault(term, 0.0); }
            return total;
        }, true);
        var semantic = bestPerPlan(doc -> doc.similarity(vector), false);
        Map<String, Double> fused = new HashMap<>();
        for (var channel : List.of(lexical, semantic)) {
            int rank = 0;
            for (String plan : channel.keySet()) {
                fused.merge(plan, 1.0 / (60 + ++rank), Double::sum);
            }
        }
        // RRF 先合并两路名次，后续加权使用合并后的名次倒数。
        Map<String, Double> ranks = new LinkedHashMap<>();
        fused.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed()
            .thenComparing(Map.Entry.comparingByKey()))
            .forEachOrdered(e -> ranks.put(e.getKey(), 1.0 / (ranks.size() + 1)));
        return new Ranking(ranks, lexical, semantic);
    }

    private Map<String, Double> bestPerPlan(ToDoubleFunction<Document> score, boolean positiveOnly) {
        Map<String, Double> result = new LinkedHashMap<>();
        // 先排案例再按方案去重，同分时保留原案例库顺序。
        documents.stream().map(d -> Map.entry(d.plan, score.applyAsDouble(d)))
            .filter(e -> !positiveOnly || e.getValue() > 0)
            .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
            .forEachOrdered(e -> result.putIfAbsent(e.getKey(), e.getValue()));
        return result;
    }
}
