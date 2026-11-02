package fit.se.smartdormitorymanagementsystemserver.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Mã xác nhận và mật khẩu mới khi đặt lại mật khẩu. */
public record PasswordResetConfirmRequest(
        @NotBlank(message = "Mã yêu cầu là bắt buộc") String requestId,
        @NotBlank(message = "Mã xác thực là bắt buộc")
                @Pattern(regexp = "\\d{6}", message = "Mã xác thực phải gồm 6 chữ số")
                String otp,
        @NotBlank(message = "Mật khẩu mới là bắt buộc")
                @Size(min = 8, max = 72, message = "Mật khẩu mới phải có từ 8 đến 72 ký tự")
                String newPassword,
        @NotBlank(message = "Vui lòng xác nhận mật khẩu mới") String confirmPassword) {}
