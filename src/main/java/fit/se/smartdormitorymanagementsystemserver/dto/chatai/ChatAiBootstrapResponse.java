package fit.se.smartdormitorymanagementsystemserver.dto.chatai;

import java.util.List;

public record ChatAiBootstrapResponse(
        boolean enabled,
        String welcomeMessage,
        String fallbackMessage,
        String language,
        List<QuickQuestionResponse> quickQuestions) {

    public record QuickQuestionResponse(String id, String textKey) {}
}
