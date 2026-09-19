package fit.se.smartdormitorymanagementsystemserver.dto.auth;

public record PasswordResetStartResponse(
        String requestId, String maskedDestination, long expiresInSeconds) {}
