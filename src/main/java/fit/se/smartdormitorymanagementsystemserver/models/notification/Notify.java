package fit.se.smartdormitorymanagementsystemserver.models.notification;

import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifySourceType;
import java.time.Instant;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Data
@Document(collection = "notifies")
@CompoundIndexes({
    @CompoundIndex(name = "notify_source_recipient_unique", def = "{'sourceType': 1, 'sourceId': 1, 'recipientId': 1}", unique = true),
    @CompoundIndex(name = "notify_inbox", def = "{'recipientId': 1, 'createdAt': -1}")
})
/** Thông báo gửi tới một người (collection notifies). */
public class Notify {
    @Id
    private String id;
    private String recipientId;
    private String recipientUsername;
    private String title;
    private String content;
    private NotifyKind kind;
    private NotificationPriority priority;
    private NotifySourceType sourceType;
    private String sourceId;
    private String createdById;
    private String createdByName;
    private String targetPath;
    private boolean requiresAcknowledgement;
    @Indexed
    private Instant readAt;
    private Instant acknowledgedAt;
    private Instant createdAt;
}
