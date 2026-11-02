package fit.se.smartdormitorymanagementsystemserver.dto.payment;

import java.time.OffsetDateTime;

/** Thông tin QR chuyển khoản: mã thanh toán, số tiền, tài khoản nhận, hạn dùng. */
public record PaymentQrResponse(String registrationId, String attemptId, String paymentCode, long amount,
        String bankCode, String accountNumber, String accountHolder, String transferContent,
        String qrImageUrl, OffsetDateTime qrExpiresAt, OffsetDateTime paymentDeadline,
        OffsetDateTime serverTime, String attemptStatus, String registrationStatus) {}
