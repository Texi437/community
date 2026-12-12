package cn.linli.workorder.matching;

import cn.linli.workorder.matching.PlanIndex.Document;
import cn.linli.workorder.matching.PlanIndex.Ranking;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.text.Normalizer;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class HandlingPlanMatcher {
    public record Suggestion(String code, String name, String situation, List<String> actions,
                             boolean hasHistory) {}
    public record Result(int compensationPercent, List<Suggestion> suggestions) {}

    record Plan(String name, String situation, List<String> actions) {}
    record Index(Map<String, Plan> plans, Map<String, Map<String, Pattern>> rules,
                 List<Document> history, List<Document> catalog, Gate gate) {}

    record Gate(double[] mean, double[] scale, double[] coefficients, double intercept) {
        boolean supports(String winner, Ranking catalog, Ranking history, double overlap) {
            double best = catalog.lexical().values().stream().findFirst().orElse(0.0);
            // 特征顺序与训练时一致。逻辑回归原始得分大于零，对应模型分数大于 0.5。
            double[] features = {
                best == 0 ? 0 : Ranking.lead(catalog.lexical(), winner) / best,
                Ranking.lead(catalog.semantic(), winner),
                catalog.semantic().get(winner),
                catalog.agree() ? 1 : 0,
                history.semantic().values().iterator().next(),
                overlap,
                history.agree() ? 1 : 0
            };
            double logit = intercept;
            for (int i = 0; i < features.length; i++) {
                logit += (features[i] - mean[i]) / scale[i] * coefficients[i];
            }
            return logit > 0;
        }
    }

    private static final Pattern SPACE = Pattern.compile("(?U)\\s+");
    private final Index index;
    private final BgeEncoder encoder;
    private final PlanIndex history;
    private final PlanIndex catalog;

    public HandlingPlanMatcher(ObjectMapper json, BgeEncoder encoder) throws IOException {
        try (var input = new ClassPathResource("matching/index.json").getInputStream()) {
            index = json.readValue(input, Index.class);
        }
        this.encoder = encoder;
        history = new PlanIndex(index.history);
        catalog = new PlanIndex(index.catalog);
    }

    /** 按工单标题和描述返回前三条建议，补偿比例只作用于缺少历史案例的方案。 */
    public Result match(String title, String description) {
        String text = SPACE.matcher(Normalizer.normalize(title + " " + description, Normalizer.Form.NFKC))
            .replaceAll(" ").strip();
        var words = PlanIndex.terms(text);
        var vector = encoder.encode(text);
        var cases = history.search(words, vector);
        var plans = catalog.search(words, vector);
        var tags = extract(text);
        Map<String, Double> elements = new HashMap<>();
        for (Document doc : history.documents()) {
            elements.merge(doc.plan(), doc.overlap(tags), Math::max);
        }
        var scores = new Scores(cases.ranks(), elements, plans.ranks());
        String winner = plans.ranks().keySet().iterator().next();
        // 两路历史检索一致时，模型分数超过 0.5 的缺例方案才可以替换首选。
        boolean supportedMissingPlan = !cases.ranks().containsKey(winner)
            && index.gate.supports(winner, plans, cases, Collections.max(elements.values()));
        int percent = cases.agree() && !supportedMissingPlan ? scores.protectFirst() : 100;
        var suggestions = scores.top(percent).stream().map(code -> {
            Plan plan = index.plans.get(code);
            return new Suggestion(code, plan.name, plan.situation, plan.actions, cases.ranks().containsKey(code));
        }).toList();
        return new Result(percent, suggestions);
    }

    private Map<String, Set<String>> extract(String text) {
        Map<String, Set<String>> tags = new HashMap<>();
        index.rules.forEach((field, rules) -> rules.forEach((tag, pattern) -> {
            if (pattern.matcher(text).find()) {
                tags.computeIfAbsent(field, k -> new HashSet<>()).add(tag);
            }
        }));
        return tags;
    }

    record Scores(Map<String, Double> history, Map<String, Double> elements, Map<String, Double> catalog) {
        private double score(String code, int percent) {
            // 历史、要素、正文各占 20%、40%、40%。缺例时将前两项按比例转给正文。
            double text = catalog.get(code);
            if (!history.containsKey(code)) { return (4 + 6 * percent / 100.0) * text; }
            return 2 * history.get(code) + 4 * elements.get(code) + 4 * text;
        }

        private Comparator<String> ranking(int percent) {
            // 分数保留 12 位小数。同分时先看历史名次，再按方案编号排序。
            return Comparator.<String>comparingDouble(code -> -Math.rint(score(code, percent) * 1e12))
                .thenComparingDouble(code -> -history.getOrDefault(code, 0.0))
                .thenComparing(Comparator.naturalOrder());
        }

        List<String> top(int percent) {
            return catalog.keySet().stream().sorted(ranking(percent)).limit(3).toList();
        }

        int protectFirst() {
            var candidates = catalog.keySet();
            String original = Collections.min(candidates, ranking(0));
            if (original.equals(Collections.min(candidates, ranking(100)))) { return 100; }
            // 缺例方案得分随补偿递增，二分查找不改变首选的最大整数比例。
            int low = 0, high = 100;
            while (high - low > 1) {
                int mid = (low + high) / 2;
                if (original.equals(Collections.min(candidates, ranking(mid)))) { low = mid; }
                else { high = mid; }
            }
            return low;
        }
    }
}
