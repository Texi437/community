package cn.linli.workorder;

import cn.linli.auth.AuthenticatedUser;
import cn.linli.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
public class VenueLedger {
    private final WorkOrderService orders;
    private final JdbcTemplate db;

    public VenueLedger(WorkOrderService orders, JdbcTemplate db) {
        this.orders = orders;
        this.db = db;
    }

    public record Report(String id, String title, String status) {}

    public List<Report> reports(AuthenticatedUser user, String kind, String id) {
        // 工作台可以查看使用记录，工单标题仍只对管理员和被指派人可见。
        return db.query("""
            SELECT w.工单编号,w.标题,w.工单状态 FROM 工单活动关联 l JOIN 诉求工单 w USING(工单编号)
            WHERE ((?='GROUP' AND l.机会编号=?) OR (?='FORMAL' AND l.活动编号=?))
                AND (?='ADMIN' OR (?='STAFF' AND w.处理人=?)) ORDER BY l.关联时间 DESC
            """,(r,n) -> new Report(r.getString(1),r.getString(2),r.getString(3)),
            kind,id,kind,id,user.role(),user.role(),user.id());
    }

    public record Use(String id, String kind, String title, String venue, long start, long end,
                      String status, int interested, int confirmed, int capacity, String rules,
                      String handler, int reports, boolean linked) {}

    private static final String USES = """
        SELECT g.机会编号 id,'GROUP' kind,o.标题 title,v.名称 venue,g.开始时间 starts,g.结束时间 ends,
            IF(g.状态='已协调' AND g.结束时间<=NOW(),'已结束',g.状态) state,
            (SELECT COUNT(*) FROM 机会响应 r WHERE r.机会编号=g.机会编号 AND r.状态<>'WITHDRAWN') willing,
            (SELECT COUNT(*) FROM 机会响应 r WHERE r.机会编号=g.机会编号 AND r.状态='CONFIRMED') participants,
            g.人数上限 capacity,g.使用规定 rules,COALESCE(u.工作人员姓名,u.昵称,'待分配') handler,
            (SELECT COUNT(*) FROM 工单活动关联 l WHERE l.机会编号=g.机会编号) reports
        FROM 场地使用记录 g JOIN 活动机会 o USING(机会编号) JOIN 场地 v ON v.场地编号=g.场地编号
        LEFT JOIN 用户账号 u ON u.用户编号=g.负责人
        UNION ALL
        SELECT a.活动编号,'FORMAL',a.标题,v.名称,a.开始时间,a.结束时间,
            CASE WHEN a.状态='CANCELLED' THEN '已取消' WHEN a.状态='ENDED' OR a.结束时间<=NOW()
                THEN '已结束' ELSE '已发布' END,-1,
            (SELECT COUNT(*) FROM 活动报名 e WHERE e.活动编号=a.活动编号 AND e.状态='CONFIRMED'),
            a.容量,v.规则,u.昵称,(SELECT COUNT(*) FROM 工单活动关联 l WHERE l.活动编号=a.活动编号)
        FROM 社区活动 a JOIN 场地 v USING(场地编号) JOIN 用户账号 u ON u.用户编号=a.发起人
        WHERE a.状态 IN ('PUBLISHED','ENDED','CANCELLED')
        """;

    public List<Use> list(AuthenticatedUser user, String orderId) {
        var order = orderId == null ? null : orders.readable(user,orderId);
        List<Use> uses = db.query("""
            SELECT s.*,l.工单编号 IS NOT NULL linked FROM (
            """ + USES + """
            ) s LEFT JOIN 工单活动关联 l ON l.工单编号=? AND
                ((s.kind='GROUP' AND l.机会编号=s.id) OR (s.kind='FORMAL' AND l.活动编号=s.id))
            ORDER BY starts DESC
            """,(r,n) -> new Use(r.getString(1),r.getString(2),r.getString(3),r.getString(4),
                r.getTimestamp(5).getTime(),r.getTimestamp(6).getTime(),r.getString(7),r.getInt(8),
                r.getInt(9),r.getInt(10),r.getString(11),r.getString(12),r.getInt(13),r.getBoolean(14)),orderId);
        if (order != null) {
            long time=order.createdAt().toEpochMilli();
            // 地点和提交时间只用于排候选，交给经办人核对实际事发时间。
            uses.sort(Comparator.comparing(Use::linked).reversed()
                .thenComparing(x -> !order.location().contains(x.venue().replaceFirst("^社区","")))
                .thenComparingLong(x -> Math.max(0,Math.max(x.start()-time,time-x.end()))));
        }
        return uses;
    }

    @Transactional
    public void link(AuthenticatedUser user,String orderId,String kind,String id) {
        var order=orders.readable(user,orderId);
        if ("NONE".equals(kind)) {
            db.update("DELETE FROM 工单活动关联 WHERE 工单编号=?",order.id());
            return;
        }
        boolean group="GROUP".equals(kind);
        String sql=group ? "SELECT COUNT(*) FROM 场地使用记录 WHERE 机会编号=?"
            : "SELECT COUNT(*) FROM 社区活动 WHERE 活动编号=? AND 状态 IN ('PUBLISHED','ENDED','CANCELLED')";
        if ((!group && !"FORMAL".equals(kind)) || db.queryForObject(sql,Integer.class,id)!=1)
            throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_USE","请选择有效场地记录");
        db.update("""
            INSERT INTO 工单活动关联(工单编号,机会编号,活动编号,经办人) VALUES (?,?,?,?) AS incoming
            ON DUPLICATE KEY UPDATE 机会编号=incoming.机会编号,活动编号=incoming.活动编号,
                经办人=incoming.经办人,关联时间=CURRENT_TIMESTAMP(6)
            """,orderId,group?id:null,group?null:id,user.id());
    }
}
