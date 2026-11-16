package fit.se.smartdormitorymanagementsystemserver.dto.notification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Bỏ đăng ký thông báo đẩy của một trình duyệt. */
public record WebPushUnsubscribeRequest(@NotBlank @Size(max = 1000) String endpoint) {
}
