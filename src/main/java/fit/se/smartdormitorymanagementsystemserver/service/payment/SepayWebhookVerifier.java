package fit.se.smartdormitorymanagementsystemserver.service.payment;

import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class SepayWebhookVerifier {
    private final SepayProperties properties;
    public SepayWebhookVerifier(SepayProperties properties) { this.properties = properties; }

    public void verify(String timestamp, String signature, byte[] rawBody) {
        if (!properties.isEnabled()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SePay is not configured");
        if (rawBody.length > 65_536) throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "Webhook payload too large");
        long seconds;
        try { seconds = Long.parseLong(timestamp); }
        catch (Exception error) { throw unauthorized(); }
        if (Math.abs(Instant.now().getEpochSecond() - seconds) > properties.getWebhookMaxSkewSeconds())
            throw unauthorized();
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.getWebhookSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            String expected = "sha256=" + HexFormat.of().formatHex(mac.doFinal(rawBody));
            if (signature == null || !MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.US_ASCII), signature.getBytes(StandardCharsets.US_ASCII)))
                throw unauthorized();
        } catch (ApiException error) { throw error; }
        catch (Exception error) { throw new IllegalStateException("Cannot verify SePay webhook", error); }
    }
    private ApiException unauthorized() { return new ApiException(HttpStatus.UNAUTHORIZED, "Invalid SePay signature"); }
}
