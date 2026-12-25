package cn.linli.workorder.matching;

import cn.linli.workorder.matching.HandlingPlanMatcher.Query;
import cn.linli.workorder.matching.PlanIndex.Document;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.*;

@Component
class CaseCorpus {
    record Sample(String group, String plan, Query query, Map<String, Integer> frequencies) {
        Sample(String group, String plan, Query query) {
            this(group, plan, query, count(query.words()));
        }

        private static Map<String, Integer> count(List<String> words) {
            Map<String, Integer> counts = new HashMap<>();
            for (String word : words) { counts.merge(word, 1, Integer::sum); }
            return counts;
        }
    }

    private record Counts(int group, int[] counts) {}
    private final List<Sample> original = new ArrayList<>();
    private final HandlingPlanMatcher matcher;

    CaseCorpus(ObjectMapper json, HandlingPlanMatcher matcher) throws IOException {
        this.matcher = matcher;
        var docs = matcher.baseline().history().documents();
        try (var stream = new ClassPathResource("matching/history-counts.json").getInputStream()) {
            Counts[] rows = json.readValue(stream, Counts[].class);
            if (rows.length != docs.size()) { throw new IOException("历史案例与词频数量不符"); }
            for (int i = 0; i < rows.length; i++) {
                Document doc = docs.get(i);
                int[] counts = rows[i].counts();
                // 词频按词项哈希排序，与已有索引对齐，不保存居民提问原文。
                var keys = doc.terms().keySet().stream().sorted().toList();
                if (counts.length != keys.size()) { throw new IOException("历史词项不匹配，行号 " + i); }
                List<String> words = new ArrayList<>();
                for (int k = 0; k < keys.size(); k++) {
                    words.addAll(Collections.nCopies(counts[k], keys.get(k)));
                }
                original.add(new Sample("base-" + rows[i].group(), doc.plan(),
                    matcher.query(words, doc.vector(), doc.tags())));
            }
        }
    }

    Sample sample(String group, String plan, String text) {
        if (!matcher.plans().containsKey(plan)) { throw new IllegalArgumentException("样本方案不在目录内"); }
        return new Sample(group, plan, matcher.query(text));
    }

    List<Sample> withOriginal(Collection<Sample> extra) {
        List<Sample> all = new ArrayList<>(original);
        all.addAll(extra);
        return all;
    }

    // 文档数量和平均长度都会影响 BM25，新增案例时需要同时重算旧案例的词项得分。
    static PlanIndex build(List<Sample> rows) {
        Map<String, Double> idf = new HashMap<>();
        double length = 0;
        for (Sample sample : rows) {
            length += sample.query.words().size();
            for (String term : sample.frequencies.keySet()) { idf.merge(term, 1.0, Double::sum); }
        }
        idf.replaceAll((key, n) -> Math.log(rows.size() - n + 0.5) - Math.log(n + 0.5));
        double floor = 0.25 * idf.values().stream().mapToDouble(Double::doubleValue).average().orElseThrow();
        double average = length / rows.size();
        List<Document> documents = new ArrayList<>();
        for (Sample sample : rows) {
            Query q = sample.query;
            double norm = 1.5 * (0.25 + 0.75 * q.words().size() / average);
            Map<String, Double> terms = new HashMap<>();
            sample.frequencies.forEach((term, count) -> {
                double weight = idf.get(term);
                terms.put(term, (weight < 0 ? floor : weight) * (count * 2.5 / (count + norm)));
            });
            documents.add(new Document(sample.plan, terms, q.vector(), q.tags()));
        }
        return new PlanIndex(documents);
    }
}
