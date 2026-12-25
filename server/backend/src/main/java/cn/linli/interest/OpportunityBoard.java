package cn.linli.interest;

import cn.linli.activity.ActivityMapper;
import cn.linli.auth.AuthenticatedUser;
import cn.linli.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.*;

@Service
public class OpportunityBoard {
    private final JdbcTemplate db;
    private final RecommendationService recommendations;
    private final Clock clock;
    private final ActivityMapper activities;

    public OpportunityBoard(JdbcTemplate db, RecommendationService recommendations, Clock clock, ActivityMapper activities) {
        this.activities = activities;
        this.db = db;
        this.recommendations = recommendations;
        this.clock = clock;
    }

    public record Option(String id, String title, String topic, long venueId, String venue, String audience,
                         String mode, String rules, int threshold, int capacity, long start, long end,
                         int interested, String response, boolean ready) {}
    public record Notice(long id, String opportunity, String title, String message, long start) {}
    public record Board(List<Option> options, List<Notice> notices) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Board read(AuthenticatedUser user) {
        var ordered = recommendations.current(user);
        Map<String,Option> options = new HashMap<>();
        db.query("""
            SELECT o.机会编号,o.标题,o.主题代码,v.场地编号,v.名称,c.适合人群,c.参与方式,
                COALESCE(g.使用规定,v.规则),c.成团人数,COALESCE(g.人数上限,v.容量),o.开始时间,o.结束时间,
                (SELECT COUNT(*) FROM 机会响应 x WHERE x.机会编号=o.机会编号 AND x.状态<>'WITHDRAWN'),
                IFNULL(r.状态,''),g.状态='已协调'
            FROM 活动机会 o JOIN 场地 v USING (场地编号)
            JOIN 场地活动配置 c ON c.场地名称=v.名称 AND c.主题代码=o.主题代码
            LEFT JOIN 机会响应 r ON r.机会编号=o.机会编号 AND r.用户编号=?
            LEFT JOIN 场地使用记录 g ON g.机会编号=o.机会编号
            WHERE o.开始时间>?
            """, r -> {
                int count = r.getInt(13);
                var option = new Option(r.getString(1),r.getString(2),r.getString(3),r.getLong(4),
                    r.getString(5),r.getString(6),r.getString(7),r.getString(8),r.getInt(9),r.getInt(10),
                    r.getTimestamp(11).getTime(),r.getTimestamp(12).getTime(),count < 5 ? -1 : count,
                    r.getString(14),r.getBoolean(15));
                options.put(option.id(),option);
            },user.id(),clock.instant());
        var notices = db.query("""
            SELECT n.通知编号,o.机会编号,o.标题,n.内容,o.开始时间
            FROM 机会通知 n JOIN 活动机会 o USING (机会编号)
            WHERE n.用户编号=? AND NOT n.已读 AND o.结束时间>? ORDER BY n.通知编号 DESC
            """,(r,n) -> new Notice(r.getLong(1),r.getString(2),r.getString(3),
                r.getString(4),r.getTimestamp(5).getTime()),user.id(),clock.instant());
        return new Board(ordered.stream().map(o -> options.get(o.id())).filter(Objects::nonNull).toList(),notices);
    }

    public int unread(long userId) {
        return count("""
            SELECT COUNT(*) FROM 机会通知 n JOIN 活动机会 o USING (机会编号)
            WHERE n.用户编号=? AND NOT n.已读 AND o.结束时间>?
            """,userId,clock.instant());
    }

    public void acknowledge(long userId,long id) {
        db.update("UPDATE 机会通知 SET 已读=1 WHERE 用户编号=? AND 通知编号=?",userId,id);
    }

    public enum Action { INTERESTED, CONFIRMED, WITHDRAWN }

    private record Plan(long venue, Instant start, Instant end, String mode, int threshold, int capacity,
                        String rules, boolean active, String status) {}

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void respond(long userId, String id, Action action) {
        // 与正式报名、发布使用同一加锁顺序，避免并发确认占用同一时段。
        db.queryForObject("SELECT 用户编号 FROM 用户账号 WHERE 用户编号=? FOR UPDATE",Long.class,userId);
        var venues = db.queryForList("SELECT 场地编号 FROM 活动机会 WHERE 机会编号=?",Long.class,id);
        if (venues.isEmpty()) throw conflict("机会已更新，请刷新");
        db.queryForObject("SELECT 场地编号 FROM 场地 WHERE 场地编号=? FOR UPDATE",Long.class,venues.get(0));
        var plans = db.query("""
            SELECT v.场地编号,o.开始时间,o.结束时间,c.参与方式,c.成团人数,
                LEAST(v.容量,IFNULL(g.人数上限,v.容量)),v.规则,
                (v.状态='ACTIVE' AND t.启用 AND o.规则版本='rule-v2' AND TIME(o.开始时间)>=v.开放时间
                  AND TIME(o.结束时间)<=v.关闭时间 AND (o.到期时间>? OR EXISTS
                    (SELECT 1 FROM 机会响应 x WHERE x.机会编号=o.机会编号 AND x.状态<>'WITHDRAWN'))),
                IFNULL(g.状态,'')
            FROM 活动机会 o JOIN 场地 v USING(场地编号) JOIN 兴趣主题 t USING(主题代码)
            JOIN 场地活动配置 c ON c.主题代码=o.主题代码 AND c.场地名称=v.名称
            LEFT JOIN 场地使用记录 g ON g.机会编号=o.机会编号 WHERE o.机会编号=? FOR UPDATE
            """,(r,n) -> new Plan(r.getLong(1),r.getTimestamp(2).toInstant(),r.getTimestamp(3).toInstant(),
                r.getString(4),r.getInt(5),r.getInt(6),r.getString(7),r.getBoolean(8),r.getString(9)),clock.instant(),id);
        if (plans.isEmpty()) throw conflict("场地安排已更新");
        Plan plan=plans.get(0);
        if (!plan.start().isAfter(clock.instant())) throw conflict("本时段已开始");
        var prior = db.queryForList("SELECT 状态 FROM 机会响应 WHERE 机会编号=? AND 用户编号=?",String.class,id,userId);
        String before = prior.isEmpty() ? "" : prior.get(0);
        if (action.name().equals(before)) return;
        boolean ready = "已协调".equals(plan.status());
        if (action == Action.WITHDRAWN) {
            if (before.isEmpty()) return;
            db.update("UPDATE 机会响应 SET 状态='WITHDRAWN' WHERE 机会编号=? AND 用户编号=?",id,userId);
            db.update("UPDATE 机会通知 SET 已读=1 WHERE 机会编号=? AND 用户编号=?",id,userId);
            if (ready && interested(id)<plan.threshold()) {
                db.update("UPDATE 场地使用记录 SET 状态='已取消' WHERE 机会编号=?",id);
                notifyParticipants(id,"意愿人数不足，本次安排已取消，场地已释放。");
            }
            return;
        }
        if (!plan.active() || "已取消".equals(plan.status()) || "FORMAL".equals(plan.mode()))
            throw conflict("请刷新活动机会或通过正式活动报名");
        if (occupied(plan,id)) throw conflict("场地已被占用，请选择其他时段");
        if (action == Action.CONFIRMED) {
            if (!ready || !"INTERESTED".equals(before)) throw conflict("需先表达意愿并等待场地确认");
            if (count("SELECT COUNT(*) FROM 机会响应 WHERE 机会编号=? AND 状态='CONFIRMED'",id)>=plan.capacity())
                throw conflict("人数已满");
            if (busy(userId,plan)) throw conflict("你已参加同时段的其他活动");
            db.update("UPDATE 机会响应 SET 状态='CONFIRMED' WHERE 机会编号=? AND 用户编号=?",id,userId);
            db.update("UPDATE 机会通知 SET 已读=1 WHERE 机会编号=? AND 用户编号=?",id,userId);
            return;
        }
        if ("CONFIRMED".equals(before)) throw conflict("已确认参加");
        if ("GROUP".equals(plan.mode()) && busy(userId,plan)) throw conflict("你已参加同时段的其他活动");
        if ("GROUP".equals(plan.mode()) && interested(id)>=plan.capacity()) throw conflict("人数已满");
        db.update("""
            INSERT INTO 机会响应(机会编号,用户编号,状态) VALUES (?,?,'INTERESTED')
            ON DUPLICATE KEY UPDATE 状态='INTERESTED'
            """,id,userId);
        if (!"GROUP".equals(plan.mode())) return;
        int total=interested(id);
        if (!ready && total>=plan.threshold()) {
            Long handler = db.queryForObject("""
                SELECT (SELECT u.用户编号 FROM 用户账号 u LEFT JOIN 场地使用记录 g ON g.负责人=u.用户编号
                    WHERE u.角色='STAFF' AND u.状态='ACTIVE'
                    GROUP BY u.用户编号 ORDER BY COUNT(g.机会编号),u.用户编号 LIMIT 1)
                """,Long.class);
            db.update("""
                INSERT INTO 场地使用记录(机会编号,场地编号,开始时间,结束时间,达标人数,人数上限,使用规定,负责人)
                VALUES (?,?,?,?,?,?,?,?)
                """,id,plan.venue(),plan.start(),plan.end(),total,plan.capacity(),plan.rules(),handler);
            activities.notifyDisplaced(plan.venue(), plan.start(), plan.end(), id);
            notifyParticipants(id,"人数已达标，场地已确认。请核对使用规定并确认参加。");
        }
    }

    private boolean occupied(Plan p,String id) {
        return count("""
            SELECT EXISTS(SELECT 1 FROM 社区活动 WHERE 场地编号=? AND 状态='PUBLISHED'
                AND 开始时间<? AND 结束时间>?) OR EXISTS(SELECT 1 FROM 场地使用记录
                WHERE 场地编号=? AND 机会编号<>? AND 状态='已协调' AND 开始时间<? AND 结束时间>?)
            """,p.venue(),p.end(),p.start(),p.venue(),id,p.end(),p.start())>0;
    }

    private boolean busy(long user,Plan p) {
        return count("""
            SELECT EXISTS(SELECT 1 FROM 活动报名 e JOIN 社区活动 a USING(活动编号)
                WHERE e.用户编号=? AND e.状态='CONFIRMED' AND a.状态='PUBLISHED'
                AND a.开始时间<? AND a.结束时间>?) OR EXISTS(SELECT 1 FROM 机会响应 r JOIN 场地使用记录 g USING(机会编号)
                WHERE r.用户编号=? AND r.状态='CONFIRMED' AND g.状态='已协调' AND g.开始时间<? AND g.结束时间>?)
            """,user,p.end(),p.start(),user,p.end(),p.start())>0;
    }

    private int count(String sql,Object... args) {
        return db.queryForObject(sql,Integer.class,args);
    }

    private int interested(String id) {
        return count("SELECT COUNT(*) FROM 机会响应 WHERE 机会编号=? AND 状态<>'WITHDRAWN'",id);
    }

    private void notifyParticipants(String id,String message) {
        db.update("UPDATE 机会通知 SET 已读=1 WHERE 机会编号=? AND NOT 已读",id);
        db.update("""
            INSERT INTO 机会通知(机会编号,用户编号,内容)
            SELECT 机会编号,用户编号,? FROM 机会响应 WHERE 机会编号=? AND 状态<>'WITHDRAWN'
            """,message,id);
    }

    private static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT,"OPPORTUNITY_CHANGED",message);
    }
}
