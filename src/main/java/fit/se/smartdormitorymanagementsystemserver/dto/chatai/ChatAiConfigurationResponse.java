package fit.se.smartdormitorymanagementsystemserver.dto.chatai;

import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import java.time.OffsetDateTime;
import java.util.List;

/** Cấu hình chat AI đang áp dụng. */
public record ChatAiConfigurationResponse(
        boolean enabled,
        boolean regulationsOnly,
        boolean allowOutOfScope,
        List<DataSourceResponse> dataSources,
        String welcomeMessage,
        String fallbackMessage,
        String tone,
        String language,
        List<QuickQuestionResponse> quickQuestions,
        OffsetDateTime updatedAt) {

    /** Tạo dữ liệu trả về từ ChatAiConfiguration. */
    public static ChatAiConfigurationResponse from(ChatAiConfiguration configuration) {
        return new ChatAiConfigurationResponse(
                configuration.isEnabled(),
                configuration.isRegulationsOnly(),
                configuration.isAllowOutOfScope(),
                configuration.getDataSources().stream()
                        .map(source -> new DataSourceResponse(
                                source.getId(), "chatAi.dataSources." + source.getId(), source.isEnabled()))
                        .toList(),
                configuration.getWelcomeMessage(),
                configuration.getFallbackMessage(),
                configuration.getTone(),
                configuration.getLanguage(),
                configuration.getQuickQuestions().stream()
                        .map(question -> new QuickQuestionResponse(question.getId(), question.getTextKey()))
                        .toList(),
                configuration.getUpdatedAt());
    }

    /** Một nguồn dữ liệu của chat AI và trạng thái bật/tắt. */
    public record DataSourceResponse(String id, String labelKey, boolean enabled) {}

    /** Một câu hỏi gợi ý đã cấu hình. */
    public record QuickQuestionResponse(String id, String textKey) {}
}
