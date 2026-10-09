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
import java.util.Map;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final SecretKey signingKey;
    private final long accessTokenMinutes;
    private final long refreshTokenHours;
    private final long mobileRefreshTokenHours;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.access-token-minutes}") long accessTokenMinutes,
            @Value("${app.jwt.refresh-token-hours}") long refreshTokenHours,
            @Value("${app.jwt.mobile-refresh-token-hours:720}") long mobileRefreshTokenHours) {
        byte[] secretBytes = secret.trim().startsWith("base64:")
                ? Decoders.BASE64.decode(secret.trim().substring("base64:".length()))
                : secret.getBytes(StandardCharsets.UTF_8);
        this.signingKey = Keys.hmacShaKeyFor(secretBytes);
        this.accessTokenMinutes = accessTokenMinutes;
        this.refreshTokenHours = refreshTokenHours;
        this.mobileRefreshTokenHours = mobileRefreshTokenHours;
    }

    public String generateAccessToken(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(accessTokenMinutes * 60);
        return Jwts.builder()
                .subject(user.getUsername())
                .id(UUID.randomUUID().toString())
                .claims(Map.of(
                        "userId", user.getId(),
                        "role", user.getRole().name(),
                        "fullName", user.getFullName()))
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey)
                .compact();
    }

    public boolean isAccessTokenValid(String token) {
        try {
            Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token);
            return true;
        } catch (Exception exception) {
            return false;
        }
    }

    public String extractUsername(String token) {
        return parseClaims(token).getSubject();
    }

    public String extractUserId(String token) {
        return parseClaims(token).get("userId", String.class);
    }

    public long getAccessTokenExpiresInSeconds() {
        return accessTokenMinutes * 60;
    }

    /** Thời hạn refresh token theo ứng dụng: web ngắn, mobile dài (giữ đăng nhập như Zalo). */
    public long getRefreshTokenHours(AuthClient client) {
        return client == AuthClient.MOBILE ? mobileRefreshTokenHours : refreshTokenHours;
    }

    public long getRefreshTokenExpiresInSeconds(AuthClient client) {
        return getRefreshTokenHours(client) * 3600;
    }

    public OffsetDateTime getRefreshTokenExpiresAt(AuthClient client) {
        return OffsetDateTime.now(ZoneOffset.UTC).plusHours(getRefreshTokenHours(client));
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
