package cn.linli.workorder.matching;

import cn.linli.common.ApiException;
import cn.linli.workorder.matching.HandlingPlanMatcher.Gate;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.*;

@Repository
class ModelStore {
    record Approved(String key, String group, String plan, String text) {}
    record Snapshot(List<String> indexed, List<String> held, int lastFitCount, Gate gate) {
        int size() { return indexed.size() + held.size(); }
        boolean valid(Set<String> approved) {
            return approved.containsAll(indexed) && approved.containsAll(held);
        }
    }
    record Run(String version, String previous, String action, boolean published,
               ModelEvaluation.Report evaluation, Long operator, Instant createdAt) {}
    record Saved(String version, Snapshot snapshot) {}

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    ModelStore(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    // 同一工单退回重审后版本变化，旧标签不能靠相同的事件组重新生效。
    private static final String REF = "SELECT SHA2(CONCAT(工单编号, ':', 版本),256) AS ref";
    private static final String APPROVED =
        " FROM 工单训练样本 WHERE 样本状态='APPROVED' ORDER BY 审核时间,工单编号";

    Set<String> approvedKeys() {
        return new LinkedHashSet<>(jdbc.queryForList(REF + APPROVED, String.class));
    }

    List<Approved> approved() {
        return jdbc.query(REF + ", 事件组, 核定方案, 训练文本" + APPROVED,
            (r, i) -> new Approved(r.getString(1), r.getString(2), r.getString(3), r.getString(4)));
    }

    static String fingerprint(Collection<String> keys) {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            keys.forEach(key -> hash.update(key.getBytes(StandardCharsets.US_ASCII)));
            return HexFormat.of().formatHex(hash.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static final String CURRENT = "SELECT 版本号,模型快照 FROM 工单模型版本 WHERE 已启用=1 ";
    private static final String LATEST = " ORDER BY 记录编号 DESC LIMIT 1";

    Optional<Saved> saved(String version) {
        String sql = CURRENT + (version == null ? "" : "AND 版本号=?") + LATEST;
        return jdbc.query(sql, (r, i) -> new Saved(r.getString(1), read(r.getString(2), Snapshot.class)),
            version == null ? new Object[0] : new Object[]{version}).stream().findFirst();
    }

    List<Run> history(int limit) {
        return jdbc.query("""
            SELECT 版本号, 上个版本, 操作, 已启用, 评估, 操作人, 创建时间
            FROM 工单模型版本 ORDER BY 记录编号 DESC LIMIT ?
            """, (r, i) -> new Run(r.getString(1), r.getString(2), r.getString(3), r.getBoolean(4),
            read(r.getString(5), ModelEvaluation.Report.class), r.getObject(6, Long.class),
            r.getTimestamp(7).toInstant()), limit);
    }

    int lastCheckedCount() {
        return jdbc.query("SELECT 审核数 FROM 工单模型版本" + LATEST, (r, i) -> r.getInt(1))
            .stream().findFirst().orElse(0);
    }

    // 只在发布时加锁。训练期间若有撤销、重新审核或切换版本，丢弃本次计算。
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRun(String version, String previous, String action, String digest,
                          ModelEvaluation.Report report, Snapshot snapshot, Long operator) {
        List<String> keys = jdbc.queryForList(REF + APPROVED + " FOR UPDATE", String.class);
        String current = jdbc.query("SELECT 版本号 FROM 工单模型版本 WHERE 已启用=1" + LATEST + " FOR UPDATE",
            (r, i) -> r.getString(1)).stream().findFirst().orElse(HandlingPlanMatcher.VERSION);
        if (!current.equals(previous) || !fingerprint(keys).equals(digest)) {
            throw new ApiException(HttpStatus.CONFLICT, "MODEL_CHANGED", "审核样本或模型版本已变化，请重新检查");
        }
        jdbc.update("""
            INSERT INTO 工单模型版本 (版本号,上个版本,操作,已启用,审核数,样本指纹,评估,模型快照,操作人)
            VALUES (?,?,?,?,?,?,?,?,?)
            """, version, previous, action, snapshot != null, keys.size(), digest, write(report), write(snapshot), operator);
    }

    private String write(Object value) {
        if (value == null) { return null; }
        try { return json.writeValueAsString(value); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("模型快照序列化失败", ex); }
    }

    private <T> T read(String value, Class<T> type) {
        if (value == null) { return null; }
        try { return json.readValue(value, type); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("无法读取模型版本记录", ex); }
    }
}
