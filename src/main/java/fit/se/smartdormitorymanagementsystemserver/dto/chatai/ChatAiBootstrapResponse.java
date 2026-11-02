package fit.se.smartdormitorymanagementsystemserver.dto.chatai;

import java.util.List;

/**
 * @param dataScope         personal | management khi người dùng tra cứu được dữ liệu qua chat; null nếu không
 * @param dataQuickQuestions câu hỏi gợi ý theo đúng các công cụ dữ liệu người dùng được dùng
 */
public record ChatAiBootstrapResponse(
        boolean enabled,
        String welcomeMessage,
        String fallbackMessage,
        String language,
        List<QuickQuestionResponse> quickQuestions,
        String dataScope,
        List<QuickQuestionResponse> dataQuickQuestions) {
    /** Một câu hỏi gợi ý hiển thị trong khung chat. */
    public record QuickQuestionResponse(String id, String textKey) {}
}
