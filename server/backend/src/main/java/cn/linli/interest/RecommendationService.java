package cn.linli.interest;

import cn.linli.auth.AuthenticatedUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import static cn.linli.interest.InterestDtos.*;

@Service
public class RecommendationService {
    private static final Logger LOG = LoggerFactory.getLogger(RecommendationService.class);
    private static final int MIN_TRAINING_USERS = 30;
    private static final List<String> TOPICS = List.of(
        "VOLUNTEERING", "READING", "FITNESS", "DANCE", "ENVIRONMENT", "MUTUAL_HELP"
    );

    private final InterestMapper mapper;
    private final InterestService interests;
    private final OpportunityService opportunities;
    private volatile double[][] centers;

    public RecommendationService(InterestMapper mapper, InterestService interests, OpportunityService opportunities) {
        this.mapper = mapper;
        this.interests = interests;
        this.opportunities = opportunities;
    }

    @Scheduled(fixedDelay = 900_000)
    public void refreshModel() {
        Map<Long, Map<String, Integer>> byResident = new LinkedHashMap<>();
        for (InterestMapper.TrainingInterestRow row : mapper.trainingInterests()) {
            byResident.computeIfAbsent(row.userId(), ignored -> new HashMap<>())
                .put(row.topicCode(), row.strength());
        }

        double[][] training = byResident.values().stream().map(RecommendationService::vector)
            .filter(Objects::nonNull).toArray(double[][]::new);
        if (training.length < MIN_TRAINING_USERS) {
            centers = null;
            return;
        }

        Fcm.Fit fit = Fcm.fit(training);
        if (fit.distinctVectors() < Fcm.CLUSTERS) {
            centers = null;
        } else if (fit.centers() != null) {
            centers = fit.centers();
        } else {
            // 未收敛时保留上一轮中心，避免一次训练失败中断推荐。
            LOG.warn("Interest groups did not converge during the scheduled refresh");
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Opportunity> current(AuthenticatedUser user) {
        double[][] model = centers;
        List<Opportunity> candidates = opportunities.current(user);
        if (candidates.isEmpty()) return candidates;
        Map<String, Integer> strengths = interests.savedStrengths(user.id());
        double[] profile = vector(strengths);
        Map<String, Double> affinities = profile == null || model == null ? Map.of()
            : topicAffinities(model, Fcm.memberships(profile, model));
        var history = new HashMap<String, Double>();
        for (var row : mapper.feedback(user.id())) {
            // 拉普拉斯平滑，首次响应不会直接得到 0 或 1 的偏好。
            history.put(row.topic() + ":" + row.venue(), (row.positive() + 1.0) / (row.total() + 2.0));
        }
        // 后续按兴趣稳定排序，同分时保留这里的行为偏好顺序。
        var learned = candidates.stream().sorted(Comparator.comparingDouble((Opportunity o) ->
            history.getOrDefault(o.topicCode() + ":" + o.venueId(), 0.5)).reversed()).toList();
        return profile == null || model == null ? learned : rank(learned, strengths, affinities);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public RecommendationPreview preview(AuthenticatedUser user, Interests request) {
        interests.requireResident(user.id());
        Map<String, Integer> strengths = request.strengths();
        interests.requireActiveTopics(strengths.keySet());

        double[][] model = centers;
        double[] profile = vector(strengths);
        List<Membership> memberships = new ArrayList<>();
        Map<String, Double> affinities = Map.of();
        if (model != null && profile != null) {
            double[] degrees = Fcm.memberships(profile, model);
            affinities = topicAffinities(model, degrees);
            for (int group = 0; group < degrees.length; group++) {
                memberships.add(new Membership(String.format(Locale.ROOT, "C%02d", group + 1), degrees[group]));
            }
        }

        List<Opportunity> candidates = opportunities.currentForSubmittedInterests().stream()
            .filter(row -> strengths.getOrDefault(row.topicCode(), 0) > 0).toList();
        return new RecommendationPreview(memberships.isEmpty() ? "RULE" : "FCM",
            memberships, rank(candidates, strengths, affinities));
    }

    private static List<Opportunity> rank(List<Opportunity> candidates, Map<String, Integer> strengths,
                                          Map<String, Double> affinities) {
        Comparator<Opportunity> order = Comparator
            .comparing((Opportunity opportunity) -> strengths.get(opportunity.topicCode()),
                Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(opportunity -> affinities.get(opportunity.topicCode()),
                Comparator.nullsLast(Comparator.reverseOrder()));
        // 先按居民评分，再按群体偏好排序。同分时保留行为偏好和时段顺序。
        return candidates.stream().sorted(order).toList();
    }

    private static double[] vector(Map<String, Integer> strengths) {
        // 缺项或全零时沿用规则排序，已填的 0 分仍是有效评分。
        double[] values = new double[TOPICS.size()];
        boolean positive = false;
        for (int dimension = 0; dimension < values.length; dimension++) {
            Integer score = strengths.get(TOPICS.get(dimension));
            if (score == null) {
                return null;
            }
            positive |= score > 0;
            values[dimension] = score / 5.0;
        }
        return positive ? values : null;
    }

    private static Map<String, Double> topicAffinities(double[][] model, double[] degrees) {
        Map<String, Double> affinities = new HashMap<>();
        for (int dimension = 0; dimension < TOPICS.size(); dimension++) {
            double score = 0;
            for (int group = 0; group < degrees.length; group++) {
                score += degrees[group] * model[group][dimension];
            }
            affinities.put(TOPICS.get(dimension), score);
        }
        return affinities;
    }
}
