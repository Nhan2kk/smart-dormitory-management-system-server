package fit.se.smartdormitorymanagementsystemserver.dto.payment;

import java.time.OffsetDateTime;

/** Trạng thái thanh toán lệ phí đăng ký. */
public record PaymentStatusResponse(String registrationId, String registrationStatus, String attemptId,
        String paymentCode, String attemptStatus, OffsetDateTime qrExpiresAt,
        OffsetDateTime paymentDeadline, OffsetDateTime paidAt, OffsetDateTime serverTime) {}
