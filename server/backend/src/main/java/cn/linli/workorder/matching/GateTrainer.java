package cn.linli.workorder.matching;

import cn.linli.workorder.matching.CaseCorpus.Sample;
import cn.linli.workorder.matching.HandlingPlanMatcher.Gate;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
class GateTrainer {
    record Observation(double[] features, boolean correct) {}
    private record Mask(int fold, String winner) {}
    private final HandlingPlanMatcher matcher;

    GateTrainer(HandlingPlanMatcher matcher) {
        this.matcher = matcher;
    }

    Gate train(List<Sample> rows) {
        Map<Mask, List<Sample>> batches = new LinkedHashMap<>();
        for (Sample row : rows) {
            Mask key = new Mask(fold(row), row.query().winner());
            batches.computeIfAbsent(key, ignored -> new ArrayList<>()).add(row);
        }
        List<Observation> data = new ArrayList<>();
        for (var entry : batches.entrySet()) {
            Mask mask = entry.getKey();
            // 按事件分折。模拟缺例时移除正文首选的历史，保留正文选错的负样本。
            var bank = CaseCorpus.build(rows.stream().filter(row -> fold(row) != mask.fold()
                && !row.plan().equals(mask.winner())).toList());
            for (Sample row : entry.getValue()) {
                data.add(new Observation(matcher.features(row.query(), bank), row.plan().equals(mask.winner())));
            }
        }
        return fit(data);
    }

    private static int fold(Sample row) {
        return Math.floorMod(row.group().hashCode(), 5);
    }

    static Gate fit(List<Observation> data) {
        int n = data.size();
        int width = data.get(0).features().length;
        double[] mean = new double[width], scale = new double[width];
        double[][] x = new double[n][width];
        for (Observation row : data) {
            for (int j = 0; j < width; j++) { mean[j] += row.features()[j] / n; }
        }
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < width; j++) {
                double centered = data.get(i).features()[j] - mean[j];
                x[i][j] = centered;
                scale[j] += centered * centered / n;
            }
        }
        for (int j = 0; j < width; j++) {
            scale[j] = scale[j] < 1e-20 ? 1 : Math.sqrt(scale[j]);
            for (double[] row : x) { row[j] /= scale[j]; }
        }

        // 标准化后用批量梯度下降拟合 L2 逻辑回归。截距不参与正则化。
        double[] weights = new double[width];
        double bias = 0;
        double step = 1.0 / (0.25 * n * (width + 1) + 1);
        for (int round = 0; round < 2000; round++) {
            double[] gradient = weights.clone();
            double offset = 0;
            for (int i = 0; i < n; i++) {
                double z = bias;
                for (int j = 0; j < width; j++) { z += x[i][j] * weights[j]; }
                double error = 1 / (1 + Math.exp(-z)) - (data.get(i).correct() ? 1 : 0);
                offset += error;
                for (int j = 0; j < width; j++) { gradient[j] += x[i][j] * error; }
            }
            double max = Math.abs(offset);
            bias -= step * offset;
            for (int j = 0; j < width; j++) {
                weights[j] -= step * gradient[j];
                max = Math.max(max, Math.abs(gradient[j]));
            }
            if (step * max < 1e-8) { break; }
        }
        for (int j = 0; j < width; j++) {
            if (!Double.isFinite(mean[j]) || !Double.isFinite(scale[j]) || !Double.isFinite(weights[j])) {
                throw new IllegalStateException("补偿模型参数异常，特征序号 " + j);
            }
        }
        if (!Double.isFinite(bias)) { throw new IllegalStateException("补偿模型截距异常"); }
        return new Gate(mean, scale, weights, bias);
    }
}
