package cn.linli.workorder.matching;

import cn.linli.workorder.matching.CaseCorpus.Sample;
import cn.linli.workorder.matching.HandlingPlanMatcher.Model;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

@Component
class ModelEvaluation {
    record Metrics(int first, int topThree) {
        boolean preserves(Metrics previous) {
            return first >= previous.first && topThree >= previous.topThree;
        }
    }

    record Report(int trainingSize, int validationSize, Metrics baseline, Metrics candidate,
                  Metrics maskedBaseline, Metrics maskedCandidate, int newErrors) {
        boolean passes() {
            return validationSize > 0 && newErrors == 0 && candidate.preserves(baseline)
                && maskedCandidate.preserves(maskedBaseline);
        }
    }

    private static final class Hits {
        private int first;
        private int topThree;

        void count(int rank) {
            if (rank == 1) { first++; }
            if (rank <= 3) { topThree++; }
        }

        Metrics metrics() { return new Metrics(first, topThree); }
    }

    private final HandlingPlanMatcher matcher;

    ModelEvaluation(HandlingPlanMatcher matcher) {
        this.matcher = matcher;
    }

    Report compare(Model active, List<Sample> oldBank, Model candidate, List<Sample> newBank,
                   List<Sample> validation) {
        Hits current = new Hits(), next = new Hits();
        Hits missing = new Hits(), nextMissing = new Hits();
        int lost = 0;
        var known = oldBank.stream().map(Sample::plan).collect(Collectors.toSet());
        for (var group : validation.stream().collect(Collectors.groupingBy(Sample::plan)).entrySet()) {
            // 同一组验证工单再测一次，临时移除正确方案的全部历史案例，保留方案正文。
            Model masked = mask(active, oldBank, group.getKey());
            Model nextMasked = mask(candidate, newBank, group.getKey());
            for (Sample row : group.getValue()) {
                int before = rank(row, active), after = rank(row, candidate);
                current.count(before);
                next.count(after);
                if (before == 1 && after != 1 && known.contains(row.plan())) { lost++; }
                missing.count(rank(row, masked));
                nextMissing.count(rank(row, nextMasked));
            }
        }
        return new Report(newBank.size(), validation.size(), current.metrics(), next.metrics(),
            missing.metrics(), nextMissing.metrics(), lost);
    }

    private Model mask(Model model, List<Sample> bank, String plan) {
        var remaining = bank.stream().filter(row -> !plan.equals(row.plan())).toList();
        return new Model(model.version(), CaseCorpus.build(remaining), model.gate());
    }

    // 推荐最多返回三项，第 4 名表示未进入前三。
    int rank(Sample row, Model model) {
        var suggestions = matcher.match(row.query(), model).suggestions();
        for (int i = 0; i < suggestions.size(); i++) {
            if (row.plan().equals(suggestions.get(i).code())) { return i + 1; }
        }
        return 4;
    }
}
