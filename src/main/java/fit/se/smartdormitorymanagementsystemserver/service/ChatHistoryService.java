package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiConversationResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiHistoryMessageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.bson.Document;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Lịch sử chat AI của người đang đăng nhập, dùng chung cho web và mobile (thay cho lưu trên từng thiết bị).
 * Dữ liệu là các lượt hỏi đáp AI service đã lưu; câu trả lời được áp lại đúng quy tắc lúc hỏi:
 * câu không bám tài liệu thì hiện câu trả lời dự phòng của BQL (trừ khi BQL cho phép trả lời ngoài phạm vi).
 */
@Service
public class ChatHistoryService {
    private static final int EXCERPT_LENGTH = 350;

    private final ChatHistoryRepository repository;
    private final CurrentUserService currentUserService;
    private final ChatAiConfigurationService configurationService;

    public ChatHistoryService(
            ChatHistoryRepository repository,
            CurrentUserService currentUserService,
            ChatAiConfigurationService configurationService) {
        this.repository = repository;
        this.currentUserService = currentUserService;
        this.configurationService = configurationService;
    }

    public List<ChatAiConversationResponse> conversations() {
        String userId = currentUserService.requireCurrentUser().getId();
        return repository.conversations(userId).stream()
                .map(row -> new ChatAiConversationResponse(
                        row.getString("_id"),
                        row.getString("title"),
                        instant(row.get("createdAt")),
                        instant(row.get("updatedAt")),
                        row.get("messageCount", Number.class).intValue()))
                .toList();
    }

    public List<ChatAiHistoryMessageResponse> messages(String conversationId) {
        String userId = currentUserService.requireCurrentUser().getId();
        List<Document> interactions = repository.messages(userId, conversationId);
        if (interactions.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy cuộc trò chuyện");
        }
        ChatAiConfiguration configuration = configurationService.getRuntimeConfiguration();
        Map<String, Document> chunks = repository.chunks(interactions.stream()
                .flatMap(interaction -> context(interaction).stream())
                .map(item -> item.getString("chunk_id"))
                .filter(Objects::nonNull)
                .distinct()
                .toList());
        return interactions.stream().map(interaction -> toMessage(interaction, chunks, configuration)).toList();
    }

    public void delete(String conversationId) {
        String userId = currentUserService.requireCurrentUser().getId();
        if (repository.delete(userId, conversationId) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy cuộc trò chuyện");
        }
    }

    private ChatAiHistoryMessageResponse toMessage(
            Document interaction, Map<String, Document> chunks, ChatAiConfiguration configuration) {
        boolean grounded = Boolean.TRUE.equals(interaction.getBoolean("grounded"));
        String answer = grounded || configuration.isAllowOutOfScope()
                ? interaction.getString("answer")
                : configuration.getFallbackMessage();
        List<ChatAiMessageResponse.CitationResponse> citations = context(interaction).stream()
                .map(item -> citation(item, chunks.get(item.getString("chunk_id"))))
                .filter(Objects::nonNull)
                .toList();
        Document feedback = interaction.get("feedback", Document.class);
        Number rating = feedback == null ? null : feedback.get("rating", Number.class);
        return new ChatAiHistoryMessageResponse(
                interaction.getString("interaction_id"),
                interaction.getString("question"),
                answer,
                citations,
                grounded,
                rating == null ? null : rating.intValue(),
                instant(interaction.get("created_at")));
    }

    /** Trích dẫn dựng lại từ đoạn tài liệu; bỏ qua nếu đoạn đã bị xoá khỏi kho tài liệu. */
    private static ChatAiMessageResponse.CitationResponse citation(Document context, Document chunk) {
        if (chunk == null) {
            return null;
        }
        String content = Objects.toString(chunk.getString("content"), "");
        Number version = chunk.get("document_version", Number.class);
        Number page = chunk.get("page_number", Number.class);
        Number score = context.get("score", Number.class);
        return new ChatAiMessageResponse.CitationResponse(
                chunk.getString("chunk_id"),
                chunk.getString("document_id"),
                version == null ? 0 : version.intValue(),
                chunk.getString("filename"),
                content.length() > EXCERPT_LENGTH ? content.substring(0, EXCERPT_LENGTH) : content,
                score == null ? 0 : score.doubleValue(),
                page == null ? null : page.intValue(),
                chunk.getString("section"));
    }

    @SuppressWarnings("unchecked")
    private static List<Document> context(Document interaction) {
        Object value = interaction.get("retrieved_context");
        return value instanceof List<?> list
                ? ((List<Object>) list).stream().filter(Document.class::isInstance).map(Document.class::cast).toList()
                : List.of();
    }

    private static Instant instant(Object value) {
        return value instanceof Date date ? date.toInstant() : null;
    }
}
