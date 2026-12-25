package cn.linli.workorder;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class WorkOrderDtos {
    private WorkOrderDtos() { }
    public enum Category {
        ENVIRONMENT("环境卫生"), FACILITY("设施维修"), SECURITY("安全隐患"), NOISE("噪声扰民"), OTHER("其他事项");

        final String label;
        Category(String label) { this.label = label; }
    }
    public enum Status { NEW, ASSIGNED, ACCEPTED, IN_PROGRESS, COMPLETED, REJECTED }
    public record Create(@NotNull UUID clientRequestId, @NotBlank @Size(max=100) String title,
                         @NotNull Category category, @NotBlank @Size(max=200) String location,
                         @NotBlank @Size(max=2000) String description) { }
    public record Version(@NotNull @Min(0) Integer version) { }
    public record Assign(@NotNull @Min(0) Integer version, @NotNull @Positive Long assigneeId) { }
    public record Note(@NotNull @Min(0) Integer version, @NotBlank @Size(max=1000) String note) { }
    public record Order(String id, long reporterId, String reporterNickname, Long assigneeId,
                        String assigneeNickname, String title, Category category, String location,
                        String description, Status status, int version, String result,
                        Instant createdAt, Instant updatedAt) {
        @JsonProperty("displayCategory")
        public String displayCategory() { return category.label; }

        @JsonProperty("displayStatus")
        public String displayStatus() {
            return switch(status) {
                case NEW -> "待审核";
                case ASSIGNED -> "已派单";
                case ACCEPTED -> "已接单";
                case IN_PROGRESS -> "处理中";
                case COMPLETED -> "已办结";
                case REJECTED -> "已驳回";
            };
        }
    }
    public record Log(long id, long actorId, String actorNickname, String actorRole, String action,
                      String fromStatus, String toStatus, String note, Instant createdAt) { }
    public record Attachment(String id, String contentType, long byteSize, String url) { }
    public record CompletionAttachment(String assetId, long logId) { }
    public record Detail(Order workOrder, List<Log> timeline, List<Attachment> attachments) { }
    public record Page(List<Order> items, long total, int page, int size) { }
    public record Staff(long id, String nickname) { }
    public record CategoryOption(Category code, String label) { }
}
