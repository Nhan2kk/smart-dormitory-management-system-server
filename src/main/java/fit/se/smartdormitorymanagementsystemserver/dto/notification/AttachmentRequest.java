package fit.se.smartdormitorymanagementsystemserver.dto.notification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;

public record AttachmentRequest(
        @NotBlank String name,
        @NotBlank String url,
        String contentType,
        @PositiveOrZero Long size) {
}
