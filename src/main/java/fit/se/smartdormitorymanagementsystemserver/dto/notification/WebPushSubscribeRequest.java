package fit.se.smartdormitorymanagementsystemserver.dto.notification;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Đăng ký thông báo đẩy của trình duyệt, đúng dạng {@code PushSubscription.toJSON()}. */
public record WebPushSubscribeRequest(
        @NotBlank @Size(max = 1000) String endpoint,
        @NotNull @Valid Keys keys) {

    /** Khóa của trình duyệt (base64url). */
    public record Keys(@NotBlank @Size(max = 200) String p256dh, @NotBlank @Size(max = 100) String auth) {
    }
}
