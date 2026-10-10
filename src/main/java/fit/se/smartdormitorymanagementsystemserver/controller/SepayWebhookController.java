package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.service.payment.SepayWebhookService;
import fit.se.smartdormitorymanagementsystemserver.service.payment.SepayWebhookVerifier;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class SepayWebhookController {
    private final SepayWebhookVerifier verifier;
    private final SepayWebhookService service;
    public SepayWebhookController(SepayWebhookVerifier verifier, SepayWebhookService service) {
        this.verifier = verifier; this.service = service;
    }
    @PostMapping(value = "/integrations/sepay/bank-webhook", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Boolean>> receive(
            @RequestHeader(value = "X-SePay-Timestamp", required = false) String timestamp,
            @RequestHeader(value = "X-SePay-Signature", required = false) String signature,
            @RequestBody byte[] body) {
        verifier.verify(timestamp, signature, body);
        service.handle(body);
        return ResponseEntity.ok(Map.of("success", true));
    }
}
