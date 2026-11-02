package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiBootstrapResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiFeedbackRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiAgentRunner;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCaller;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCallerResolver;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolRegistry;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolScope;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Điều phối chat AI: dữ liệu mở khung chat, gửi câu hỏi (RAG nội quy hoặc agent tra dữ liệu) và đánh giá. */
@Service
public class ChatAiService {
    private static final int MAX_DATA_QUICK_QUESTIONS = 12;

    private final ChatAiConfigurationService configurationService;
    private final CurrentUserService currentUserService;
    private final AiChatClient aiChatClient;
    private final ChatAiToolRegistry toolRegistry;
    private final ChatAiCallerResolver callerResolver;
    private final ChatAiAgentRunner agentRunner;

    /** Tạo dịch vụ chat AI. */
    public ChatAiService(
            ChatAiConfigurationService configurationService,
            CurrentUserService currentUserService,
            AiChatClient aiChatClient,
            ChatAiToolRegistry toolRegistry,
            ChatAiCallerResolver callerResolver,
            ChatAiAgentRunner agentRunner) {
        this.configurationService = configurationService;
        this.currentUserService = currentUserService;
        this.aiChatClient = aiChatClient;
        this.toolRegistry = toolRegistry;
        this.callerResolver = callerResolver;
        this.agentRunner = agentRunner;
    }

    /** Trạng thái bật/tắt, câu hỏi gợi ý theo công cụ người dùng được dùng và hội thoại gần đây. */
    public ChatAiBootstrapResponse getChatBootstrap() {
        ChatAiConfiguration configuration = configurationService.getRuntimeConfiguration();
        List<ChatAiTool> tools = toolRegistry.availableFor(callerResolver.current(), configuration);
        List<String> dataQuestionKeys = tools.stream()
                .flatMap(tool -> tool.suggestionKeys().stream())
                .distinct()
                .limit(MAX_DATA_QUICK_QUESTIONS)
                .toList();
        return new ChatAiBootstrapResponse(
                configuration.isEnabled(),
                configuration.getWelcomeMessage(),
                configuration.getFallbackMessage(),
                configuration.getLanguage(),
                configuration.getQuickQuestions().stream()
                        .map(question -> new ChatAiBootstrapResponse.QuickQuestionResponse(
                                question.getId(), question.getTextKey()))
                        .toList(),
                tools.isEmpty() ? null : scopeOf(callerResolver.current()),
                IntStream.range(0, dataQuestionKeys.size())
                        .mapToObj(index -> new ChatAiBootstrapResponse.QuickQuestionResponse(
                                "data-" + (index + 1), dataQuestionKeys.get(index)))
                        .toList());
    }

    /**
     * Trả lời câu hỏi: dùng agent với công cụ theo quyền khi bật nguồn dữ liệu, ngược lại hỏi theo nội quy;
     * chat tắt hoặc AI lỗi thì trả câu trả lời dự phòng.
     */
    public ChatAiMessageResponse sendMessage(ChatAiMessageRequest request) {
        User user = currentUserService.requireCurrentUser();
        ChatAiConfiguration configuration = configurationService.getRuntimeConfiguration();
        if (!configuration.isEnabled()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Chat AI đang tạm dừng hoạt động");
        }

        boolean regulationsEnabled = configuration.getDataSources().stream()
                .anyMatch(source -> "regulations".equals(source.getId()) && source.isEnabled());

        // Có công cụ dữ liệu (đã lọc theo vai trò, quyền và nguồn được bật): đi luồng tra cứu dữ liệu.
        ChatAiCaller caller = callerResolver.current();
        List<ChatAiTool> tools = toolRegistry.availableFor(caller, configuration);
        if (!tools.isEmpty()) {
            return agentRunner.ask(
                    caller, tools, configuration, request.question().trim(), request.conversationId(),
                    regulationsEnabled);
        }

        if (!regulationsEnabled && !configuration.isAllowOutOfScope()) {
            return fallbackResponse(request.conversationId(), configuration.getFallbackMessage());
        }

        ChatAiMessageResponse response = aiChatClient.askQuestion(
                request.question().trim(),
                request.conversationId(),
                user.getId(),
                configuration.getTone(),
                configuration.getLanguage(),
                configuration.isAllowOutOfScope(),
                regulationsEnabled);
        if (response.grounded() || response.outOfScopeAnswer()) return response;
        return new ChatAiMessageResponse(
                response.interactionId(),
                response.conversationId(),
                configuration.getFallbackMessage(),
                response.citations(),
                false,
                false);
    }

    /** Gửi đánh giá của người dùng cho một câu trả lời. */
    public void submitMessageFeedback(String interactionId, ChatAiFeedbackRequest request) {
        currentUserService.requireCurrentUser();
        aiChatClient.submitFeedback(interactionId, request.rating(), request.comment());
    }

    /** Câu trả lời dự phòng khi chat bị tắt hoặc AI không phản hồi. */
    private ChatAiMessageResponse fallbackResponse(String conversationId, String fallbackMessage) {
        String resolvedConversationId = conversationId == null || conversationId.isBlank()
                ? UUID.randomUUID().toString()
                : conversationId;
        return new ChatAiMessageResponse(
                null, resolvedConversationId, fallbackMessage, List.of(), false, false);
    }

    /** Nhóm dữ liệu của cuộc trò chuyện theo vai trò người hỏi (không theo công cụ đầu tiên trong danh sách). */
    private static String scopeOf(ChatAiCaller caller) {
        ChatAiToolScope scope = caller.role() == UserRole.STUDENT ? ChatAiToolScope.PERSONAL : ChatAiToolScope.MANAGEMENT;
        return scope.wireValue();
    }
}
