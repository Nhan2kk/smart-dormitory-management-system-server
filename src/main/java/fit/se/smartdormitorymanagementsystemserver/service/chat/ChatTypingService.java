package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.TypingEvent;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatConversation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/**
 * Tín hiệu "đang soạn tin" giữa sinh viên và Ban quản lý: chỉ chuyển tiếp qua WebSocket ({@code /queue/chat-typing}),
 * không lưu. Phía nhận hiện dấu ba chấm vài giây sau tín hiệu cuối; client gửi lặp lại khi vẫn đang gõ.
 */
@Service
public class ChatTypingService {
    private static final Logger LOG = LoggerFactory.getLogger(ChatTypingService.class);
    private static final String DESTINATION = "/queue/chat-typing";

    private final SimpMessagingTemplate messaging;
    private final ChatConversationService conversations;
    private final ChatParticipantResolver participants;
    private final ChatAccessPolicy access;

    /** Tạo dịch vụ tín hiệu đang soạn tin. */
    public ChatTypingService(
            SimpMessagingTemplate messaging,
            ChatConversationService conversations,
            ChatParticipantResolver participants,
            ChatAccessPolicy access) {
        this.messaging = messaging;
        this.conversations = conversations;
        this.participants = participants;
        this.access = access;
    }

    /** Sinh viên đang soạn tin: báo cho nhân viên đang xem hộp thư. */
    public void studentTyping() {
        User student = access.student();
        ChatConversation conversation = conversations.mineDocument();
        TypingEvent event = new TypingEvent(conversation.getId(), "STUDENT", student.getFullName());
        for (User staff : participants.staff()) send(staff, event);
    }

    /** Nhân viên đang soạn trả lời: báo cho sinh viên của cuộc trò chuyện. */
    public void staffTyping(String conversationId) {
        User staff = access.reply();
        ChatConversation conversation = conversations.require(conversationId);
        TypingEvent event = new TypingEvent(conversation.getId(), "STAFF", staff.getFullName());
        participants.student(conversation.getStudentId()).ifPresent(student -> send(student, event));
    }

    private void send(User user, TypingEvent event) {
        try {
            messaging.convertAndSendToUser(user.getUsername(), DESTINATION, event);
        } catch (RuntimeException exception) {
            LOG.debug("Typing signal not delivered to {}", user.getUsername());
        }
    }
}
