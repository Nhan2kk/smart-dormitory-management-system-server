package fit.se.smartdormitorymanagementsystemserver.dto.auth;

import jakarta.validation.constraints.NotBlank;

public record AuthRefreshRequest(
        @NotBlank(message = "refreshToken is required") String refreshToken) {
}