package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.service.payment.SepayWebhookService;
import fit.se.smartdormitorymanagementsystemserver.service.payment.SepayWebhookVerifier;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Webhook nhận giao dịch chuyển khoản từ SePay. */
@RestController
public class SepayWebhookController {
    private final SepayWebhookVerifier verifier;
    private final SepayWebhookService service;

    /** Tạo controller dùng bộ xác thực chữ ký và service xử lý webhook. */
    public SepayWebhookController(SepayWebhookVerifier verifier, SepayWebhookService service) {
        this.verifier = verifier;
        this.service = service;
    }

    /** Xác thực chữ ký HMAC rồi ghi nhận giao dịch, khớp với khoản cần thanh toán. */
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
