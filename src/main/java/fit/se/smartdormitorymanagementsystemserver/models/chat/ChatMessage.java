package fit.se.smartdormitorymanagementsystemserver.models.chat;

import fit.se.smartdormitorymanagementsystemserver.enums.*;
import java.time.Instant;
import java.util.List;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.*;
import org.springframework.data.mongodb.core.mapping.Document;

@Data
@Document("chat_messages")
@CompoundIndexes({
    @CompoundIndex(name="chat_history", def="{'conversationId':1,'createdAt':-1,'_id':-1}"),
    @CompoundIndex(name="chat_message_retry", def="{'conversationId':1,'clientMessageId':1}", unique=true)
})
public class ChatMessage {
    @Id private String id;
    private String conversationId, senderId, senderName;
    private ChatSenderRole senderRole;
    private ChatMessageType type;
    private String linkedRequestId, content, clientMessageId;
    private List<ChatAttachment> attachments = List.of();
    private Instant createdAt;
}
