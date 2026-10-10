package fit.se.smartdormitorymanagementsystemserver.dto.payment;

import java.time.OffsetDateTime;

public record BillPaymentStatusResponse(String billId, String billStatus, String attemptId, String paymentCode,
        String attemptStatus, OffsetDateTime qrExpiresAt, OffsetDateTime paidAt, OffsetDateTime serverTime) {}
