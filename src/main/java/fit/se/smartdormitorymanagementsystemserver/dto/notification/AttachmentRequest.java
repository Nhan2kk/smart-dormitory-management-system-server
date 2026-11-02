package fit.se.smartdormitorymanagementsystemserver.dto.notification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;

/** Tệp đính kèm của thông báo. */
public record AttachmentRequest(
        @NotBlank String name,
        @NotBlank String url,
        String contentType,
        @PositiveOrZero Long size) {
}
