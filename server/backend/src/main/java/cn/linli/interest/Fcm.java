package cn.linli.interest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

final class Fcm {
    static final int CLUSTERS = 4;
    private static final int MAX_ITERATIONS = 300;
    private static final double TOLERANCE = 1e-5;
    private static final long[] SEEDS = {42, 43, 44};

    private record Candidate(double[][] centers, double objective) {}

    record Fit(int distinctVectors, double[][] centers) {}

    private Fcm() {}

    static Fit fit(double[][] samples) {
        // 初始中心从不同评分中抽取，拟合使用全部样本。
        Map<String, double[]> distinct = new LinkedHashMap<>();
        for (double[] sample : samples) {
            distinct.putIfAbsent(Arrays.toString(sample), sample);
        }
        if (distinct.size() < CLUSTERS) {
            return new Fit(distinct.size(), null);
        }

        Candidate best = null;
        for (long seed : SEEDS) {
            List<double[]> shuffled = new ArrayList<>(distinct.values());
            Collections.shuffle(shuffled, new Random(seed));
            double[][] initial = shuffled.subList(0, CLUSTERS).toArray(double[][]::new);
            Candidate attempt = iterate(samples, initial);
            if (attempt != null && (best == null || attempt.objective() < best.objective())) {
                best = attempt;
            }
        }
        return new Fit(distinct.size(), best == null ? null : best.centers());
    }

    static double[] memberships(double[] sample, double[][] centers) {
        double[] weights = new double[centers.length];
        double smallest = Double.POSITIVE_INFINITY;
        int coincident = 0;
        for (int group = 0; group < centers.length; group++) {
            double squared = squaredDistance(sample, centers[group]);
            weights[group] = squared;
            smallest = Math.min(smallest, squared);
            if (squared == 0.0) {
                coincident++;
            }
        }
        if (coincident != 0) {
            // The distance ratio is undefined at zero, so coincident centers share the weight.
            for (int group = 0; group < weights.length; group++) {
                weights[group] = weights[group] == 0.0 ? 1.0 / coincident : 0.0;
            }
            return weights;
        }

        // For m = 2, this is the normalized inverse of squared distance.
        double total = 0;
        for (int group = 0; group < weights.length; group++) {
            weights[group] = smallest / weights[group];
            total += weights[group];
        }
        for (int group = 0; group < weights.length; group++) {
            weights[group] /= total;
        }
        return weights;
    }

    private static Candidate iterate(double[][] samples, double[][] centers) {
        double[][] membership = membershipMatrix(samples, centers);
        for (int iteration = 1; iteration <= MAX_ITERATIONS; iteration++) {
            double[][] nextCenters = weightedCenters(samples, membership, centers.length);
            if (nextCenters == null) {
                return null;
            }

            double[][] nextMembership = membershipMatrix(samples, nextCenters);
            double change = 0;
            for (int i = 0; i < samples.length; i++) {
                for (int group = 0; group < centers.length; group++) {
                    change = Math.max(change, Math.abs(nextMembership[i][group] - membership[i][group]));
                }
            }
            centers = nextCenters;
            membership = nextMembership;
            if (change <= TOLERANCE) {
                return new Candidate(centers, objective(samples, centers, membership));
            }
        }
        return null;
    }

    private static double[][] membershipMatrix(double[][] samples, double[][] centers) {
        double[][] matrix = new double[samples.length][];
        for (int i = 0; i < samples.length; i++) {
            matrix[i] = memberships(samples[i], centers);
        }
        return matrix;
    }

    private static double[][] weightedCenters(double[][] samples, double[][] membership, int groups) {
        int dimensions = samples[0].length;
        double[][] centers = new double[groups][dimensions];
        for (int group = 0; group < groups; group++) {
            double total = 0;
            for (int i = 0; i < samples.length; i++) {
                double degree = membership[i][group];
                double weight = degree * degree;
                total += weight;
                for (int dimension = 0; dimension < dimensions; dimension++) {
                    centers[group][dimension] += weight * samples[i][dimension];
                }
            }
            if (total == 0.0) {
                return null;
            }
            for (int dimension = 0; dimension < dimensions; dimension++) {
                centers[group][dimension] /= total;
            }
        }
        return centers;
    }

    private static double objective(double[][] samples, double[][] centers, double[][] membership) {
        double total = 0;
        for (int i = 0; i < samples.length; i++) {
            for (int group = 0; group < centers.length; group++) {
                double degree = membership[i][group];
                total += degree * degree * squaredDistance(samples[i], centers[group]);
            }
        }
        return total;
    }

    private static double squaredDistance(double[] sample, double[] center) {
        double squared = 0;
        for (int dimension = 0; dimension < sample.length; dimension++) {
            double delta = sample[dimension] - center[dimension];
            squared += delta * delta;
        }
        return squared;
    }
}
