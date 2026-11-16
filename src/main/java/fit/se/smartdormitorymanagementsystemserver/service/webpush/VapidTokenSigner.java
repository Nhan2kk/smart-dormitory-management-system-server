package fit.se.smartdormitorymanagementsystemserver.service.webpush;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ký JWT VAPID (RFC 8292, ES256) cho từng dịch vụ đẩy. Token dùng lại cho cùng {@code aud} tới khi gần
 * hết hạn để không phải ký lại mỗi lần gửi.
 */
public class VapidTokenSigner {
    private static final Duration LIFETIME = Duration.ofHours(12);
    private static final Duration RENEW_BEFORE = Duration.ofHours(1);

    private record CachedToken(String header, long expiresAt) {}

    private final ECPrivateKey privateKey;
    private final String publicKey;
    private final String subject;
    private final Clock clock;
    private final Map<String, CachedToken> cache = new ConcurrentHashMap<>();

    public VapidTokenSigner(ECPrivateKey privateKey, String publicKey, String subject, Clock clock) {
        this.privateKey = privateKey;
        this.publicKey = publicKey;
        this.subject = subject;
        this.clock = clock;
    }

    /** Giá trị header {@code Authorization} cho endpoint này: {@code vapid t=<jwt>, k=<khóa công khai>}. */
    public String authorization(URI endpoint) throws GeneralSecurityException {
        String audience = endpoint.getScheme() + "://" + endpoint.getRawAuthority();
        long now = clock.instant().getEpochSecond();
        CachedToken cached = cache.get(audience);
        if (cached != null && cached.expiresAt() - RENEW_BEFORE.toSeconds() > now) {
            return cached.header();
        }
        long expiresAt = now + LIFETIME.toSeconds();
        String header = "vapid t=" + sign(audience, expiresAt) + ", k=" + publicKey;
        cache.put(audience, new CachedToken(header, expiresAt));
        return header;
    }

    /** JWT {@code {"typ":"JWT","alg":"ES256"}.{"aud","exp","sub"}} ký bằng khóa VAPID. */
    String sign(String audience, long expiresAt) throws GeneralSecurityException {
        String head = base64("{\"typ\":\"JWT\",\"alg\":\"ES256\"}");
        String claims = base64("{\"aud\":\"" + json(audience) + "\",\"exp\":" + expiresAt
                + ",\"sub\":\"" + json(subject) + "\"}");
        String unsigned = head + "." + claims;
        // P1363: chữ ký r || s 64 byte đúng định dạng JWS (không phải DER).
        Signature signature = Signature.getInstance("SHA256withECDSAinP1363Format");
        signature.initSign(privateKey);
        signature.update(unsigned.getBytes(StandardCharsets.US_ASCII));
        return unsigned + "." + VapidKeys.encode(signature.sign());
    }

    private static String base64(String value) {
        return VapidKeys.encode(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String json(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
