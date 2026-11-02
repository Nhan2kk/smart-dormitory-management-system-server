package fit.se.smartdormitorymanagementsystemserver.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Mật khẩu hiện tại và mật khẩu mới. */
public record ChangePasswordRequest(
        @NotBlank(message = "Mật khẩu hiện tại là bắt buộc") String currentPassword,
        @NotBlank(message = "Mật khẩu mới là bắt buộc")
                @Size(min = 8, max = 72, message = "Mật khẩu mới phải có từ 8 đến 72 ký tự")
                String newPassword,
        @NotBlank(message = "Vui lòng xác nhận mật khẩu mới") String confirmPassword) {}
