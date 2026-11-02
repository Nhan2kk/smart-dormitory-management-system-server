package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiBootstrapResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiConversationRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiConversationResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiFeedbackRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiHistoryMessageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.ChatAiService;
import fit.se.smartdormitorymanagementsystemserver.service.ChatHistoryService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API trò chuyện với trợ lý AI cho người dùng đã đăng nhập. */
@RestController
@RequestMapping("/chat-ai")
@PreAuthorize("isAuthenticated()")
public class ChatAiController {
    private final ChatAiService chatAiService;
    private final ChatHistoryService chatHistoryService;

    /** Tạo controller dùng service chat AI và lịch sử hội thoại. */
    public ChatAiController(ChatAiService chatAiService, ChatHistoryService chatHistoryService) {
        this.chatAiService = chatAiService;
        this.chatHistoryService = chatHistoryService;
    }

    /** Dữ liệu mở khung chat: lời chào, câu hỏi gợi ý, hội thoại gần đây. */
    @PostMapping("/bootstrap")
    public ChatAiBootstrapResponse getChatBootstrap() {
        return chatAiService.getChatBootstrap();
    }

    /** Gửi câu hỏi tới trợ lý AI và nhận câu trả lời (theo quyền của người hỏi). */
    @PostMapping("/messages")
    public ChatAiMessageResponse sendChatMessage(@Valid @RequestBody ChatAiMessageRequest request) {
        return chatAiService.sendMessage(request);
    }

    /** Lịch sử trò chuyện của người đang đăng nhập (dùng chung web và mobile), mới cập nhật trước. */
    @ReadRateLimit(key = "chatAi.getConversations")
    @PostMapping("/conversations")
    public List<ChatAiConversationResponse> getConversations() {
        return chatHistoryService.conversations();
    }

    /** Các lượt hỏi đáp trong một cuộc trò chuyện của chính người dùng. */
    @ReadRateLimit(key = "chatAi.getConversationMessages")
    @PostMapping("/conversations/messages")
    public List<ChatAiHistoryMessageResponse> getConversationMessages(
            @Valid @RequestBody ChatAiConversationRequest request) {
        return chatHistoryService.messages(request.conversationId());
    }

    /** Xóa một hội thoại của người dùng. */
    @PostMapping("/conversations/delete")
    public ResponseEntity<Void> deleteConversation(@Valid @RequestBody ChatAiConversationRequest request) {
        chatHistoryService.delete(request.conversationId());
        return ResponseEntity.noContent().build();
    }

    /** Đánh giá hữu ích/không hữu ích cho một câu trả lời. */
    @PostMapping("/interactions/{interactionId}/feedback")
    public ResponseEntity<Void> submitChatMessageFeedback(
            @PathVariable String interactionId,
            @Valid @RequestBody ChatAiFeedbackRequest request) {
        chatAiService.submitMessageFeedback(interactionId, request);
        return ResponseEntity.noContent().build();
    }
}
