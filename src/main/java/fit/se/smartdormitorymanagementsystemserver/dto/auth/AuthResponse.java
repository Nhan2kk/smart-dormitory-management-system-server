package fit.se.smartdormitorymanagementsystemserver.dto.auth;

/** Kết quả đăng nhập: access token, refresh token, thời hạn và thông tin tài khoản. */
public record AuthResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long accessTokenExpiresInSeconds,
        long refreshTokenExpiresInSeconds,
        AuthUserResponse user) {
}