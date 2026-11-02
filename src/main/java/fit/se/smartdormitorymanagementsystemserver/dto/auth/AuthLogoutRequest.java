package fit.se.smartdormitorymanagementsystemserver.dto.auth;

import jakarta.validation.constraints.NotBlank;

/** Refresh token cần thu hồi khi đăng xuất. */
public record AuthLogoutRequest(
        @NotBlank(message = "refreshToken is required") String refreshToken) {
}