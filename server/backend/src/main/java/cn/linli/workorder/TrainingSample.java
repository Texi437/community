package cn.linli.workorder;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TrainingSample(String workOrderId, String eventGroup, State status, String modelVersion,
                             String firstPlan, String secondPlan, String thirdPlan, Integer compensationPercent,
                             String feedbackPlan, String proposedPlan, Long submittedBy, Instant submittedAt,
                             String approvedPlan, String trainingText, String reviewNote, Long reviewedBy,
                             Instant reviewedAt, int version, Instant updatedAt) {
    public enum State { PENDING_COMPLETION, PENDING_FEEDBACK, PENDING_REVIEW, APPROVED, EXCLUDED, REVOKED }
    public enum Action { APPROVE, RETURN, EXCLUDE, REVOKE }

    public record Feedback(@NotNull @Min(0) Integer version, @Size(max = 80) String planCode,
                           @Size(max = 300) String proposedPlan) {}
    public record Review(@NotNull @Min(0) Integer version, @NotNull Action action,
                         @Size(max = 80) String planCode, @Size(max = 2101) String trainingText,
                         @Size(max = 300) String note, UUID duplicateOf) {}
    public record Page(List<TrainingSample> items, long total, int page, int size) {}
    public record Example(String eventGroup, String text, String planCode) {}
    public record Examples(List<Example> items, long total, int page, int size) {}

    // null 表示未反馈或缺少派单快照，0 表示实际方案不在前三。
    @JsonProperty
    public Integer selectedRank() {
        if (modelVersion == null || submittedAt == null) { return null; }
        if (firstPlan.equals(feedbackPlan)) { return 1; }
        if (secondPlan.equals(feedbackPlan)) { return 2; }
        return thirdPlan.equals(feedbackPlan) ? 3 : 0;
    }
}
