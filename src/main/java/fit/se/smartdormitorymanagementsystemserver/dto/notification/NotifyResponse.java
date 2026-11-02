package fit.se.smartdormitorymanagementsystemserver.dto.notification;

import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifySourceType;
import fit.se.smartdormitorymanagementsystemserver.models.notification.Notify;
import java.time.Instant;

/** Một thông báo trong hộp thư người dùng. */
public record NotifyResponse(
        String id,
        String title,
        String content,
        NotifyKind kind,
        NotificationPriority priority,
        NotifySourceType sourceType,
        String sourceId,
        String createdById,
        String createdByName,
        String targetPath,
        boolean requiresAcknowledgement,
        Instant readAt,
        Instant acknowledgedAt,
        Instant createdAt) {

    /** Tạo dữ liệu trả về từ Notify. */
    public static NotifyResponse from(Notify value) {
        return new NotifyResponse(
                value.getId(), value.getTitle(), value.getContent(), value.getKind(), value.getPriority(),
                value.getSourceType(), value.getSourceId(), value.getCreatedById(), value.getCreatedByName(),
                value.getTargetPath(),
                value.isRequiresAcknowledgement(), value.getReadAt(), value.getAcknowledgedAt(),
                value.getCreatedAt());
    }
}
