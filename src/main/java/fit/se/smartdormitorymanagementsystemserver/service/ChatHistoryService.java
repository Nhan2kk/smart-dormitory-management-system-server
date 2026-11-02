package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiConversationResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiHistoryMessageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCallerResolver;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolRegistry;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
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
    static final String HIDDEN_DATA_ANSWER_VI =
            "Câu trả lời này chứa dữ liệu mà tài khoản của bạn hiện không còn được xem.";
    static final String HIDDEN_DATA_ANSWER_EN =
            "This answer contains data your account is no longer allowed to view.";

    private final ChatHistoryRepository repository;
    private final CurrentUserService currentUserService;
    private final ChatAiConfigurationService configurationService;
    private final ChatAiToolRegistry toolRegistry;
    private final ChatAiCallerResolver callerResolver;

    /** Tạo dịch vụ lịch sử chat. */
    public ChatHistoryService(
            ChatHistoryRepository repository,
            CurrentUserService currentUserService,
            ChatAiConfigurationService configurationService,
            ChatAiToolRegistry toolRegistry,
            ChatAiCallerResolver callerResolver) {
        this.repository = repository;
        this.currentUserService = currentUserService;
        this.configurationService = configurationService;
        this.toolRegistry = toolRegistry;
        this.callerResolver = callerResolver;
    }

    /** Các hội thoại của người dùng hiện tại, mới nhất trước. */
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

    /** Tin nhắn của một hội thoại; câu trả lời dùng dữ liệu người dùng nay không còn quyền xem bị ẩn. */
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
        // Câu trả lời dữ liệu chỉ hiện lại khi mọi công cụ tạo ra nó vẫn được phép ở thời điểm xem lịch sử.
        var caller = callerResolver.current();
        List<ChatAiTool> availableTools = toolRegistry.availableFor(caller, configuration);
        Set<String> allowedTools = availableTools.stream()
                .map(ChatAiTool::name)
                .collect(Collectors.toSet());
        Map<String, Set<String>> toolAuthorities = availableTools.stream().collect(Collectors.toMap(
                ChatAiTool::name, tool -> tool.requiredAuthorities().stream()
                        .filter(caller::has).collect(Collectors.toSet())));
        return interactions.stream()
                .map(interaction -> toMessage(interaction, chunks, configuration, allowedTools, toolAuthorities))
                .toList();
    }

    /** Xóa hội thoại của người dùng; không có thì 404. */
    public void delete(String conversationId) {
        String userId = currentUserService.requireCurrentUser().getId();
        if (repository.delete(userId, conversationId) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy cuộc trò chuyện");
        }
    }

    /** Một tin nhắn lịch sử kèm trích dẫn; ẩn nội dung nếu quyền hiện tại không còn đủ. */
    private ChatAiHistoryMessageResponse toMessage(
            Document interaction,
            Map<String, Document> chunks,
            ChatAiConfiguration configuration,
            Set<String> allowedTools,
            Map<String, Set<String>> toolAuthorities) {
        boolean grounded = Boolean.TRUE.equals(interaction.getBoolean("grounded"));
        // Câu trả lời luồng tra cứu dữ liệu đã được kiểm soát lúc trả lời (có dữ liệu hoặc câu từ chối chuẩn).
        boolean dataIntent = "DATA".equals(interaction.getString("intent"));
        String answer;
        if (dataIntent && (!allowedTools.containsAll(toolsUsed(interaction))
                || !historyPermissionsAllowed(interaction, toolAuthorities))) {
            answer = "en".equals(configuration.getLanguage()) ? HIDDEN_DATA_ANSWER_EN : HIDDEN_DATA_ANSWER_VI;
        } else {
            answer = grounded || dataIntent || configuration.isAllowOutOfScope()
                    ? interaction.getString("answer")
                    : configuration.getFallbackMessage();
        }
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

    /** Quyền hiện tại còn bao gồm các quyền đã dùng khi trả lời không. */
    private static boolean historyPermissionsAllowed(Document interaction, Map<String, Set<String>> current) {
        Object raw = interaction.get("tool_authorities");
        Map<?, ?> saved = raw instanceof Map<?, ?> map ? map : Map.of();
        for (String tool : toolsUsed(interaction)) {
            Object required = saved.get(tool);
            if (Set.of("yeu_cau_dang_cho", "xem_yeu_cau_cua_toi").contains(tool)
                    && (!(required instanceof List<?> list) || list.isEmpty())) {
                return false;
            }
            if (required instanceof List<?> permissions
                    && !current.getOrDefault(tool, Set.of()).containsAll(permissions)) return false;
        }
        return true;
    }

    /** Các công cụ đã dùng trong lượt trả lời. */
    private static List<String> toolsUsed(Document interaction) {
        Object value = interaction.get("tools_used");
        return value instanceof List<?> list
                ? list.stream().filter(String.class::isInstance).map(String.class::cast).toList()
                : List.of();
    }

    /** Các đoạn tài liệu đã dùng làm ngữ cảnh. */
    @SuppressWarnings("unchecked")
    private static List<Document> context(Document interaction) {
        Object value = interaction.get("retrieved_context");
        return value instanceof List<?> list
                ? ((List<Object>) list).stream().filter(Document.class::isInstance).map(Document.class::cast).toList()
                : List.of();
    }

    /** Thời điểm từ giá trị Date của MongoDB. */
    private static Instant instant(Object value) {
        return value instanceof Date date ? date.toInstant() : null;
    }
}
