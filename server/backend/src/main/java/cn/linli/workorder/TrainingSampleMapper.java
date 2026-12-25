package cn.linli.workorder;

import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface TrainingSampleMapper {
    String SELECT = """
        SELECT 工单编号 AS work_order_id, 事件组 AS event_group, 样本状态 AS status, 模型版本 AS model_version,
               首选方案 AS first_plan, 次选方案 AS second_plan, 第三方案 AS third_plan, 补偿比例 AS compensation_percent,
               反馈方案 AS feedback_plan, 新方案说明 AS proposed_plan, 反馈人 AS submitted_by, 反馈时间 AS submitted_at,
               核定方案 AS approved_plan, 训练文本 AS training_text, 审核意见 AS review_note, 审核人 AS reviewed_by,
               审核时间 AS reviewed_at, 版本 AS version, 更新时间 AS updated_at
        FROM 工单训练样本
        """;

    // 升级前已存在的在办工单在下次流转时补登记，已有的派单快照和审核记录不变。
    @Insert("""
        INSERT INTO 工单训练样本 (工单编号, 事件组, 样本状态) VALUES (#{id}, #{group}, #{state})
        ON DUPLICATE KEY UPDATE 工单编号 = 工单编号
        """)
    void register(@Param("id") String id, @Param("group") String group, @Param("state") TrainingSample.State state);

    @Update("""
        UPDATE 工单训练样本 SET 模型版本=#{model}, 首选方案=#{codes[0]}, 次选方案=#{codes[1]},
               第三方案=#{codes[2]}, 补偿比例=#{percent}
        WHERE 工单编号=#{id} AND 模型版本 IS NULL AND 样本状态='PENDING_COMPLETION'
        """)
    void snapshot(@Param("id") String id, @Param("model") String model,
                  @Param("codes") List<String> codes, @Param("percent") int percent);

    @Update("""
        UPDATE 工单训练样本 SET 样本状态=#{state}, 审核意见=#{reason}, 版本=版本+1
        WHERE 工单编号=#{id} AND 样本状态='PENDING_COMPLETION'
        """)
    int finish(@Param("id") String id, @Param("state") TrainingSample.State state, @Param("reason") String reason);

    @Select(SELECT + " WHERE 工单编号=#{id}")
    TrainingSample find(String id);

    @Select(SELECT + " WHERE (#{status} IS NULL OR 样本状态=#{status}) ORDER BY 更新时间 DESC,工单编号 LIMIT #{size} OFFSET #{offset}")
    List<TrainingSample> list(@Param("status") TrainingSample.State status, @Param("size") int size,
                              @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM 工单训练样本 WHERE (#{status} IS NULL OR 样本状态=#{status})")
    long count(@Param("status") TrainingSample.State status);

    @Update("""
        UPDATE 工单训练样本 SET 反馈方案=#{plan}, 新方案说明=#{proposal}, 反馈人=#{user},
               反馈时间=CURRENT_TIMESTAMP(6), 样本状态='PENDING_REVIEW', 版本=版本+1
        WHERE 工单编号=#{id} AND 版本=#{version} AND 样本状态='PENDING_FEEDBACK'
        """)
    int feedback(@Param("id") String id, @Param("version") int version, @Param("user") long user,
                 @Param("plan") String plan, @Param("proposal") String proposal);

    @Update("""
        UPDATE 工单训练样本 SET 样本状态=#{state}, 核定方案=#{plan}, 训练文本=#{text}, 事件组=#{group},
               审核人=#{user}, 审核时间=CURRENT_TIMESTAMP(6), 审核意见=#{note}, 版本=版本+1
        WHERE 工单编号=#{id} AND 版本=#{version} AND 样本状态=#{oldState}
        """)
    int review(@Param("id") String id, @Param("version") int version, @Param("user") long user,
               @Param("oldState") TrainingSample.State oldState, @Param("state") TrainingSample.State state,
               @Param("plan") String plan, @Param("text") String text, @Param("group") String group,
               @Param("note") String note);

    @Select("""
        SELECT 事件组 AS event_group, 训练文本 AS text, 核定方案 AS plan_code
        FROM 工单训练样本 WHERE 样本状态='APPROVED' ORDER BY 事件组 LIMIT #{size} OFFSET #{offset}
        """)
    List<TrainingSample.Example> examples(@Param("size") int size, @Param("offset") long offset);
}
