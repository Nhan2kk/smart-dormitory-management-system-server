package fit.se.smartdormitorymanagementsystemserver.dto.auth;

public record AuthResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long accessTokenExpiresInSeconds,
        long refreshTokenExpiresInSeconds,
        AuthUserResponse user) {
}