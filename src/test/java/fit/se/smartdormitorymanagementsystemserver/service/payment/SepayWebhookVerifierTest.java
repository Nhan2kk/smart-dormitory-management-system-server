package fit.se.smartdormitorymanagementsystemserver.service.payment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class SepayWebhookVerifierTest {
    private final SepayProperties properties = new SepayProperties();
    private final SepayWebhookVerifier verifier;

    SepayWebhookVerifierTest() {
        properties.setEnabled(true);
        properties.setWebhookSecret("test-secret");
        properties.setWebhookMaxSkewSeconds(300);
        verifier = new SepayWebhookVerifier(properties);
    }

    @Test void acceptsAuthenticRawBody() throws Exception {
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        byte[] body = "{\"id\":1, \"content\":\"thanh toán\"}".getBytes(StandardCharsets.UTF_8);
        assertDoesNotThrow(() -> verifier.verify(timestamp, sign(timestamp, body), body));
    }

    @Test void rejectsTamperedBodyAndSignature() throws Exception {
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        byte[] body = "{\"id\":1}".getBytes(StandardCharsets.UTF_8);
        assertThrows(ApiException.class, () -> verifier.verify(timestamp, sign(timestamp, body),
                "{\"id\":2}".getBytes(StandardCharsets.UTF_8)));
        assertThrows(ApiException.class, () -> verifier.verify(timestamp, "sha256=bad", body));
    }

    @Test void rejectsOldTimestamp() throws Exception {
        String timestamp = String.valueOf(Instant.now().minusSeconds(301).getEpochSecond());
        byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
        assertThrows(ApiException.class, () -> verifier.verify(timestamp, sign(timestamp, body), body));
    }

    private String sign(String timestamp, byte[] body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(properties.getWebhookSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
        return "sha256=" + HexFormat.of().formatHex(mac.doFinal(body));
    }
}
