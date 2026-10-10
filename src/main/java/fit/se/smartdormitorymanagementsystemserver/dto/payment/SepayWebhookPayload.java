package fit.se.smartdormitorymanagementsystemserver.dto.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SepayWebhookPayload(Long id, String gateway, String accountNumber, String subAccount,
        String code, String content, Long transferAmount, String transferType,
        String transactionDate, String referenceCode, String description) {}
