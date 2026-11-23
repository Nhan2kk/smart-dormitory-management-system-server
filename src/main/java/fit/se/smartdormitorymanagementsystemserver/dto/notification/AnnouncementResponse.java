package fit.se.smartdormitorymanagementsystemserver.dto.notification;

import fit.se.smartdormitorymanagementsystemserver.enums.AnnouncementRecurrence;
import fit.se.smartdormitorymanagementsystemserver.enums.AnnouncementStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.models.notification.Announcement;
import fit.se.smartdormitorymanagementsystemserver.models.notification.NotificationAttachment;
import java.time.Instant;
import java.util.List;

/** Thông báo chung kèm trạng thái. */
public record AnnouncementResponse(
        String id,
        String code,
        String title,
        String content,
        String type,
        NotifyKind kind,
        NotificationPriority priority,
        AnnouncementStatus status,
        AudienceRequest audience,
        int recipientCount,
        boolean requiresAcknowledgement,
        List<NotificationAttachment> attachments,
        String targetPath,
        Instant scheduledAt,
        Instant publishedAt,
        Instant expiresAt,
        AnnouncementRecurrence recurrence,
        Instant recurrenceEndsAt,
        Instant nextRunAt,
        long recurrenceRunCount,
        String recurrenceParentId,
        String createdById,
        String createdByName,
        String createdByRole,
        Instant createdAt,
        Instant updatedAt) {

    /** Tạo dữ liệu trả về từ Announcement. */
    public static AnnouncementResponse from(Announcement value) {
        AudienceRequest audience = new AudienceRequest(
                value.getAudience().getType(), value.getAudience().getTargetIds());
        return new AnnouncementResponse(
                value.getId(), value.getCode(), value.getTitle(), value.getContent(), value.getType(),
                value.getKind(), value.getPriority(), value.getStatus(), audience,
                value.getRecipientCount(), value.isRequiresAcknowledgement(), value.getAttachments(),
                value.getTargetPath(), value.getScheduledAt(), value.getPublishedAt(), value.getExpiresAt(),
                value.getRecurrence() == null ? AnnouncementRecurrence.NONE : value.getRecurrence(),
                value.getRecurrenceEndsAt(), value.getNextRunAt(), value.getRecurrenceRunCount(),
                value.getRecurrenceParentId(),
                value.getCreatedById(), value.getCreatedByName(), value.getCreatedByRole(),
                value.getCreatedAt(), value.getUpdatedAt());
    }
}
