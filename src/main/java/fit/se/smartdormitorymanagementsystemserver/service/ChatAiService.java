package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiBootstrapResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiFeedbackRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class ChatAiService {
    private final ChatAiConfigurationService configurationService;
    private final CurrentUserService currentUserService;
    private final AiChatClient aiChatClient;

    public ChatAiService(
            ChatAiConfigurationService configurationService,
            CurrentUserService currentUserService,
            AiChatClient aiChatClient) {
        this.configurationService = configurationService;
        this.currentUserService = currentUserService;
        this.aiChatClient = aiChatClient;
    }

    public ChatAiBootstrapResponse getChatBootstrap() {
        ChatAiConfiguration configuration = configurationService.getRuntimeConfiguration();
        return new ChatAiBootstrapResponse(
                configuration.isEnabled(),
                configuration.getWelcomeMessage(),
                configuration.getFallbackMessage(),
                configuration.getLanguage(),
                configuration.getQuickQuestions().stream()
                        .map(question -> new ChatAiBootstrapResponse.QuickQuestionResponse(
                                question.getId(), question.getTextKey()))
                        .toList());
    }

    public ChatAiMessageResponse sendMessage(ChatAiMessageRequest request) {
        User user = currentUserService.requireCurrentUser();
        ChatAiConfiguration configuration = configurationService.getRuntimeConfiguration();
        if (!configuration.isEnabled()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Chat AI đang tạm dừng hoạt động");
        }

        boolean regulationsEnabled = configuration.getDataSources().stream()
                .anyMatch(source -> "regulations".equals(source.getId()) && source.isEnabled());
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

    public void submitMessageFeedback(String interactionId, ChatAiFeedbackRequest request) {
        currentUserService.requireCurrentUser();
        aiChatClient.submitFeedback(interactionId, request.rating(), request.comment());
    }

    private ChatAiMessageResponse fallbackResponse(String conversationId, String fallbackMessage) {
        String resolvedConversationId = conversationId == null || conversationId.isBlank()
                ? java.util.UUID.randomUUID().toString()
                : conversationId;
        return new ChatAiMessageResponse(
                null, resolvedConversationId, fallbackMessage, List.of(), false, false);
    }
}
