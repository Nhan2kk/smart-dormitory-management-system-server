package fit.se.smartdormitorymanagementsystemserver.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordResetStartRequest(
        @NotBlank(message = "Email là bắt buộc")
                @Size(max = 150, message = "Email không hợp lệ")
                String email) {}
