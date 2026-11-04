package fit.se.smartdormitorymanagementsystemserver.repository;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatConversation;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface ChatConversationRepository extends MongoRepository<ChatConversation,String> {
    Optional<ChatConversation> findByStudentId(String studentId);
}
