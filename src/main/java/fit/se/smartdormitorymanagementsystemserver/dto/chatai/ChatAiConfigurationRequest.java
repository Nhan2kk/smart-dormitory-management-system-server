package fit.se.smartdormitorymanagementsystemserver.dto.chatai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Cấu hình chat AI cần lưu: nguồn dữ liệu và câu hỏi gợi ý. */
public record ChatAiConfigurationRequest(
        boolean enabled,
        boolean regulationsOnly,
        boolean allowOutOfScope,
        @NotEmpty @Valid List<DataSourceRequest> dataSources,
        @NotBlank @Size(max = 300) String welcomeMessage,
        @NotBlank @Size(max = 300) String fallbackMessage,
        @NotBlank @Pattern(regexp = "friendly|concise|formal") String tone,
        @NotBlank @Pattern(regexp = "vi|en") String language,
        @NotNull @Size(max = 20) @Valid List<QuickQuestionRequest> quickQuestions) {

    /** Bật/tắt một nguồn dữ liệu cho chat AI. */
    public record DataSourceRequest(@NotBlank String id, boolean enabled) {}

    /** Một câu hỏi gợi ý cần lưu. */
    public record QuickQuestionRequest(
            @NotBlank @Size(max = 60) String id,
            @NotBlank @Size(max = 300) String textKey) {}
}
