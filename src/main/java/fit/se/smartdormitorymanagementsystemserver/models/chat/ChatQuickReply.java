package fit.se.smartdormitorymanagementsystemserver.models.chat;

import java.time.Instant;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Data
@Document("chat_quick_replies")
public class ChatQuickReply {
    @Id private String id;
    private String title, shortcut, content, createdById;
    private boolean active = true;
    private int sortOrder;
    private Instant updatedAt;
}
