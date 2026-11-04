package fit.se.smartdormitorymanagementsystemserver.repository;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatMessage;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface ChatMessageRepository extends MongoRepository<ChatMessage,String> {
    Optional<ChatMessage> findByConversationIdAndClientMessageId(String conversationId,String clientMessageId);
}
