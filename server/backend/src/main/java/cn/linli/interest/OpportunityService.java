package cn.linli.interest;

import cn.linli.auth.AuthenticatedUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static cn.linli.interest.InterestDtos.Opportunity;
import static cn.linli.interest.InterestDtos.Slot;
import static cn.linli.interest.InterestMapper.*;

@Service
public class OpportunityService {
    private static final Logger LOG = LoggerFactory.getLogger(OpportunityService.class);
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final int HORIZON_DAYS = 14;
    private static final Duration SNAPSHOT_LIFETIME = Duration.ofMinutes(30);
    private static final int PRIVACY_THRESHOLD = 5;
    private static final String SOURCE = "RULE";
    private static final String RULE_VERSION = "rule-v2";
    private static final String LOCK_NAME = "CONCAT('linli:opportunities:', LEFT(SHA2(DATABASE(), 256), 40))";

    private final InterestMapper mapper;
    private final Clock clock;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate refreshTransaction;

    public OpportunityService(InterestMapper mapper, Clock clock, JdbcTemplate jdbc,
                              PlatformTransactionManager transactions) {
        this.mapper = mapper;
        this.clock = clock;
        this.jdbc = jdbc;
        this.refreshTransaction = new TransactionTemplate(transactions);
        this.refreshTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.refreshTransaction.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    }

    public List<Opportunity> current(AuthenticatedUser user) {
        return currentForSavedUser(user.id());
    }

    List<Opportunity> currentForSubmittedInterests() {
        return currentForSavedUser(null);
    }

    private List<Opportunity> currentForSavedUser(Long userId) {
        return mapper.currentOpportunities(userId, clock.instant()).stream()
            .map(OpportunityService::publicView).toList();
    }

    @Scheduled(fixedDelayString = "${linli.opportunities.refresh-interval-ms:900000}")
    public void scheduledRefresh() {
        try {
            refresh();
        } catch (RuntimeException ex) {
            LOG.warn("Activity opportunity refresh failed ({})", ex.getClass().getSimpleName());
        }
    }

    void refresh() {
        refreshTransaction.executeWithoutResult(status -> {
            if (acquireRefreshLock()) {
                refreshSnapshot();
            }
        });
    }

    private boolean acquireRefreshLock() {
        Integer acquired = jdbc.queryForObject("SELECT GET_LOCK(" + LOCK_NAME + ", 0)", Integer.class);
        if (!Integer.valueOf(1).equals(acquired)) {
            return false;
        }
        // 命名锁属于连接，事务结束后用同一连接释放，再归还连接池。
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                try {
                    Integer released = jdbc.queryForObject("SELECT RELEASE_LOCK(" + LOCK_NAME + ")", Integer.class);
                    if (!Integer.valueOf(1).equals(released)) {
                        LOG.warn("Activity opportunity refresh lock was unavailable during release");
                    }
                } catch (RuntimeException ex) {
                    LOG.warn("Activity opportunity refresh lock release failed ({})", ex.getClass().getSimpleName());
                }
            }
        });
        return true;
    }

    private record Schedule(long venue, String topic, String title, String audience,
                            LocalTime preferred, int minutes) {}

    private void refreshSnapshot() {
        Instant generated = clock.instant().truncatedTo(ChronoUnit.MICROS);
        List<Schedule> schedules = jdbc.query("""
            SELECT v.场地编号,c.主题代码,c.标题,c.适合人群,c.建议开始,c.时长分钟
            FROM 场地活动配置 c JOIN 场地 v ON c.场地名称=v.名称
            JOIN 兴趣主题 t ON t.主题代码=c.主题代码 AND t.启用
            WHERE v.状态='ACTIVE' AND c.成团人数<=v.容量 ORDER BY v.场地编号,c.主题代码
            """, (r,n) -> new Schedule(r.getLong(1), r.getString(2), r.getString(3), r.getString(4),
                r.getTime(5).toLocalTime(), r.getInt(6)));
        Instant end = generated.plus(Duration.ofDays(HORIZON_DAYS));
        var windows = jdbc.query("""
            SELECT DISTINCT GREATEST(s.开始时间,?) AS startAt,s.结束时间
            FROM 空闲时段 s JOIN 参与意愿 p USING (用户编号) JOIN 用户账号 u USING (用户编号)
            WHERE u.状态='ACTIVE' AND p.意愿='WILLING' AND p.有效期>? AND s.结束时间>? AND s.开始时间<?
            ORDER BY startAt
            """, (r,n) -> new Slot(r.getTimestamp(1).toInstant(),r.getTimestamp(2).toInstant()),
            generated,generated,generated,end);
        var demand = new LinkedHashMap<Slot,List<DemandRow>>();
        // 先锁场地，再检查占用，和正式活动发布使用相同的顺序。
        var venues = mapper.activeVenueIds().stream().map(mapper::lockOpenVenue)
            .filter(Objects::nonNull).toList();
        for (VenueRow venue : venues) {
            List<OccupiedSlot> occupied = mapper.occupied(venue.id(), generated, end);
            for (Schedule rule : schedules) {
                if (rule.venue() != venue.id()) continue;
                var byDay = new LinkedHashMap<LocalDate,List<OpportunityRow>>();
                for (Slot slot : candidates(generated, rule.preferred(), rule.minutes(), windows, venue.opensAt())) {
                    if (!usable(slot, venue, occupied, generated)) continue;
                    var counts = demand.computeIfAbsent(slot, k -> mapper.demand(k.startsAt(), k.endsAt()));
                    var count = counts.stream().filter(x -> x.topicCode().equals(rule.topic())).findFirst()
                        .orElse(new DemandRow(rule.topic(),rule.title(),0,0,0));
                    var row = new OpportunityRow(UUID.randomUUID().toString(), rule.topic(), venue.id(),
                        slot.startsAt(),slot.endsAt(),rule.title(),rule.audience(),count.potentialCount(),
                        count.willingCount(),count.availableCount(),SOURCE,RULE_VERSION,generated,generated.plus(SNAPSHOT_LIFETIME));
                    var day = slot.startsAt().atZone(BUSINESS_ZONE).toLocalDate();
                    byDay.computeIfAbsent(day,k -> new ArrayList<>()).add(row);
                }
                // 同一天最多保留两个备选，共同空闲人数相同时优先配置时段。
                for (var choices : byDay.values()) {
                    choices.stream().sorted(java.util.Comparator.comparingInt(OpportunityRow::availableCount).reversed())
                        .limit(2).forEach(mapper::upsertOpportunity);
                }
            }
        }
        mapper.pruneRules(generated);
    }

    static List<Slot> candidates(Instant now, LocalTime preferred, int minutes, List<Slot> windows, LocalTime opens) {
        LocalDate today = now.atZone(BUSINESS_ZONE).toLocalDate();
        Instant horizon = now.plus(Duration.ofDays(HORIZON_DAYS));
        var slots = new java.util.LinkedHashSet<Slot>();
        Duration length = Duration.ofMinutes(minutes);
        for (int day = 0; day <= HORIZON_DAYS; day++) {
            LocalDate date = today.plusDays(day);
            Instant opening = date.atTime(opens).atZone(BUSINESS_ZONE).toInstant();
            Instant base = date.atTime(preferred.isBefore(opens) ? opens : preferred).atZone(BUSINESS_ZONE).toInstant();
            slots.add(new Slot(base,base.plus(length)));
            // 建议时段被占用时，保留相邻的可用时间供居民改选。
            if (!base.minus(length).isBefore(opening)) slots.add(new Slot(base.minus(length),base));
            slots.add(new Slot(base.plus(length),base.plus(length).plus(length)));
            for (Slot window : windows) {
                if (window.endsAt().isBefore(opening)) continue;
                Instant start = window.startsAt().isAfter(opening) ? window.startsAt() : opening;
                if (!start.isAfter(now)) {
                    long halfHour = Duration.ofMinutes(30).toSeconds();
                    start = Instant.ofEpochSecond((now.getEpochSecond() / halfHour + 1) * halfHour);
                }
                if (!start.atZone(BUSINESS_ZONE).toLocalDate().equals(date)) continue;
                if (!start.plus(length).isAfter(window.endsAt())) slots.add(new Slot(start,start.plus(length)));
            }
        }
        return slots.stream().filter(s -> s.startsAt().isAfter(now) && !s.endsAt().isAfter(horizon)
            && s.startsAt().atZone(BUSINESS_ZONE).toLocalDate().equals(s.endsAt().atZone(BUSINESS_ZONE).toLocalDate())).toList();
    }

    static boolean usable(Slot slot, VenueRow venue, List<OccupiedSlot> occupied, Instant now) {
        return slot.startsAt().isAfter(now)
            && !slot.startsAt().atZone(BUSINESS_ZONE).toLocalTime().isBefore(venue.opensAt())
            && !slot.endsAt().atZone(BUSINESS_ZONE).toLocalTime().isAfter(venue.closesAt())
            && occupied.stream().noneMatch(existing ->
                existing.startsAt().isBefore(slot.endsAt()) && existing.endsAt().isAfter(slot.startsAt()));
    }

    static Opportunity publicView(OpportunityRow row) {
        // 三项人数一起隐藏，避免通过差值推算小群体人数。
        boolean showExactCount = row.potentialCount() >= PRIVACY_THRESHOLD
            && row.willingCount() >= PRIVACY_THRESHOLD && row.availableCount() >= PRIVACY_THRESHOLD;
        return new Opportunity(row.id(), row.topicCode(), row.venueId(), row.startsAt(), row.endsAt(), row.title(),
            row.reason(), showExactCount ? row.potentialCount() : null, showExactCount ? row.willingCount() : null,
            showExactCount ? row.availableCount() : null, showExactCount, row.sourceType(), row.sourceVersion(),
            row.generatedAt(), row.expiresAt());
    }
}
