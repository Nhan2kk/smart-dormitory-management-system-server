package fit.se.smartdormitorymanagementsystemserver.service.payment;

import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Xác thực chữ ký HMAC-SHA256 và thời điểm của webhook SePay. */
@Component
public class SepayWebhookVerifier {
    private static final Logger log = LoggerFactory.getLogger(SepayWebhookVerifier.class);
    private final SepayProperties properties;
    /** Tạo bộ xác thực dùng khóa webhook trong cấu hình. */
    public SepayWebhookVerifier(SepayProperties properties) {
        this.properties = properties;
    }

    /** Từ chối webhook khi SePay tắt, thiếu/sai chữ ký hoặc thời điểm lệch quá xa (chống phát lại). */
    public void verify(String timestamp, String signature, byte[] rawBody) {
        if (!properties.isEnabled()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SePay is not configured");
        if (rawBody.length > 65_536) throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "Webhook payload too large");
        long seconds;
        try { seconds = Long.parseLong(timestamp); }
        catch (Exception error) { throw unauthorized("missing or invalid X-SePay-Timestamp header"); }
        if (Math.abs(Instant.now().getEpochSecond() - seconds) > properties.getWebhookMaxSkewSeconds())
            throw unauthorized("timestamp skew " + (Instant.now().getEpochSecond() - seconds) + "s");
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.getWebhookSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            String expected = "sha256=" + HexFormat.of().formatHex(mac.doFinal(rawBody));
            if (signature == null || !MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.US_ASCII), signature.getBytes(StandardCharsets.US_ASCII)))
                throw unauthorized(signature == null ? "missing X-SePay-Signature header" : "signature mismatch");
        } catch (ApiException error) { throw error; }
        catch (Exception error) { throw new IllegalStateException("Cannot verify SePay webhook", error); }
    }
    /** Ghi lý do từ chối (không ghi secret/chữ ký) để tra cứu khi SePay báo webhook lỗi 401. */
    private ApiException unauthorized(String reason) {
        log.warn("Rejected SePay webhook: {}", reason);
        return new ApiException(HttpStatus.UNAUTHORIZED, "Invalid SePay signature");
    }
}
