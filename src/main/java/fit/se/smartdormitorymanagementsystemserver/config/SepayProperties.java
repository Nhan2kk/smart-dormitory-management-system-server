package fit.se.smartdormitorymanagementsystemserver.config;

import jakarta.annotation.PostConstruct;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.payment.sepay")
public class SepayProperties {
    private boolean enabled;
    private String webhookSecret;
    private long webhookMaxSkewSeconds = 300;
    private String bankAccountNumber;
    private String bankCode;
    private String accountHolder;
    private String paymentCodePrefix = "KTX";
    private long qrTtlMinutes = 15;
    private long qrMinRemainingSeconds = 60;
    private long expiryGraceMinutes = 5;
    private String qrImageBaseUrl = "https://vietqr.app/img";

    @PostConstruct
    void validate() {
        if (enabled && (blank(webhookSecret) || blank(bankAccountNumber) || blank(bankCode)
                || blank(accountHolder))) {
            throw new IllegalStateException("SePay is enabled but webhook secret or bank account configuration is missing");
        }
        if (!paymentCodePrefix.matches("[A-Z]+") || paymentCodePrefix.length() > 12
                || qrTtlMinutes < 1 || expiryGraceMinutes < 0 || webhookMaxSkewSeconds < 1) {
            throw new IllegalStateException("Invalid SePay configuration");
        }
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
