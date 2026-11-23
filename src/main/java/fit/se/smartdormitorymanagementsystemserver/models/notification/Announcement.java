package fit.se.smartdormitorymanagementsystemserver.models.notification;

import fit.se.smartdormitorymanagementsystemserver.enums.AnnouncementRecurrence;
import fit.se.smartdormitorymanagementsystemserver.enums.AnnouncementStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/** Thông báo chung (collection announcements). */
@Data
@Document(collection = "announcements")
public class Announcement {
    @Id
    private String id;
    private String code;
    private String title;
    private String content;
    private String type;
    private NotifyKind kind;
    private NotificationPriority priority;
    private AnnouncementStatus status;
    private NotificationAudience audience;
    private List<String> resolvedRecipientIds = new ArrayList<>();
    private int recipientCount;
    private int publishFailures;
    private boolean requiresAcknowledgement;
    private List<NotificationAttachment> attachments = new ArrayList<>();
    private String targetPath;
    @Indexed
    private Instant scheduledAt;
    @Indexed
    private Instant publishedAt;
    @Indexed
    private Instant expiresAt;
    /** Chu kỳ lặp lại (chỉ ở thông báo gốc); NONE/null = gửi một lần. */
    private AnnouncementRecurrence recurrence = AnnouncementRecurrence.NONE;
    /** Ngày dừng lặp (null = lặp mãi tới khi người quản lý dừng). */
    private Instant recurrenceEndsAt;
    /** Mốc của lần gửi đầu tiên, các lần sau tính từ mốc này. */
    private Instant recurrenceAnchorAt;
    /** Số lần đã gửi (kể cả lần đầu). */
    private long recurrenceRunCount;
    /** Lần gửi lặp tiếp theo; null khi không lặp hoặc đã dừng. */
    @Indexed
    private Instant nextRunAt;
    /** Thông báo gốc đã sinh ra bản gửi lặp này (null với thông báo gốc / gửi một lần). */
    @Indexed
    private String recurrenceParentId;
    private String createdById;
    private String createdByName;
    private String createdByRole;
    private Instant createdAt;
    private Instant updatedAt;
    @Version
    private Long version;
}
