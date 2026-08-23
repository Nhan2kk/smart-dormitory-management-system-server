package fit.se.smartdormitorymanagementsystemserver.dto.auth;

import jakarta.validation.constraints.NotBlank;

public record AuthLogoutRequest(
        @NotBlank(message = "refreshToken is required") String refreshToken) {
}