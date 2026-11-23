package fit.se.smartdormitorymanagementsystemserver.security;

import fit.se.smartdormitorymanagementsystemserver.enums.AuthClient;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Tạo và kiểm tra JWT (access token) và thời hạn refresh token theo loại client. */
@Service
public class JwtService {
    private static final String SESSION_CLAIM = "sid";
    private final SecretKey signingKey;
    private final long accessTokenMinutes;
    private final long refreshTokenHours;
    private final long mobileRefreshTokenHours;

    /** Khởi tạo khóa ký (chuỗi thường hoặc {@code base64:...}) và thời hạn token từ cấu hình. */
    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.access-token-minutes}") long accessTokenMinutes,
            @Value("${app.jwt.refresh-token-hours}") long refreshTokenHours,
            @Value("${app.jwt.mobile-refresh-token-hours:8760}") long mobileRefreshTokenHours) {
        byte[] secretBytes = secret.trim().startsWith("base64:")
                ? Decoders.BASE64.decode(secret.trim().substring("base64:".length()))
                : secret.getBytes(StandardCharsets.UTF_8);
        this.signingKey = Keys.hmacShaKeyFor(secretBytes);
        this.accessTokenMinutes = accessTokenMinutes;
        this.refreshTokenHours = refreshTokenHours;
        this.mobileRefreshTokenHours = mobileRefreshTokenHours;
    }

    /**
     * Tạo access token chứa tên đăng nhập, id, vai trò; hết hạn sau số phút cấu hình. Token mobile kèm id phiên
     * ({@code sid}) để chặn máy đã bị đăng nhập đè.
     */
    public String generateAccessToken(User user, String sessionId) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(accessTokenMinutes * 60);
        Map<String, Object> claims = new HashMap<>(Map.of(
                "userId", user.getId(),
                "role", user.getRole().name(),
                "fullName", user.getFullName()));
        if (sessionId != null) claims.put(SESSION_CLAIM, sessionId);
        return Jwts.builder()
                .subject(user.getUsername())
                .id(UUID.randomUUID().toString())
                .claims(claims)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey)
                .compact();
    }

    /** Token đúng chữ ký và chưa hết hạn. */
    public boolean isAccessTokenValid(String token) {
        try {
            Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token);
            return true;
        } catch (Exception exception) {
            return false;
        }
    }

    /** Tên đăng nhập trong token. */
    public String extractUsername(String token) {
        return parseClaims(token).getSubject();
    }

    /** Id phiên mobile trong token; null với token web. */
    public String extractSessionId(String token) {
        return parseClaims(token).get(SESSION_CLAIM, String.class);
    }

    /** Id người dùng trong token. */
    public String extractUserId(String token) {
        return parseClaims(token).get("userId", String.class);
    }

    /** Thời hạn access token tính bằng giây. */
    public long getAccessTokenExpiresInSeconds() {
        return accessTokenMinutes * 60;
    }

    /** Thời hạn refresh token theo ứng dụng: web ngắn, mobile dài (giữ đăng nhập như Zalo). */
    public long getRefreshTokenHours(AuthClient client) {
        return client == AuthClient.MOBILE ? mobileRefreshTokenHours : refreshTokenHours;
    }

    /** Thời hạn refresh token (giây) theo loại client (web/mobile). */
    public long getRefreshTokenExpiresInSeconds(AuthClient client) {
        return getRefreshTokenHours(client) * 3600;
    }

    /** Thời điểm hết hạn của refresh token cấp ngay lúc này. */
    public OffsetDateTime getRefreshTokenExpiresAt(AuthClient client) {
        return OffsetDateTime.now(ZoneOffset.UTC).plusHours(getRefreshTokenHours(client));
    }

    /** Giải mã và kiểm tra chữ ký token, trả các claim. */
    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
