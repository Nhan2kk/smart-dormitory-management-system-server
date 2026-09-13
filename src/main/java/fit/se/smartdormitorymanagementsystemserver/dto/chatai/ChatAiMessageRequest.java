package fit.se.smartdormitorymanagementsystemserver.dto.chatai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatAiMessageRequest(
        @NotBlank @Size(min = 2, max = 2000) String question,
        @Size(max = 100) String conversationId) {}
