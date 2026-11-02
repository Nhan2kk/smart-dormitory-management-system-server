package fit.se.smartdormitorymanagementsystemserver.dto.auth;

import jakarta.validation.constraints.NotBlank;

/** Refresh token dùng để lấy access token mới. */
public record AuthRefreshRequest(
        @NotBlank(message = "refreshToken is required") String refreshToken) {
}