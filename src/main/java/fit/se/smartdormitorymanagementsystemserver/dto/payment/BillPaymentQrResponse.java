package fit.se.smartdormitorymanagementsystemserver.dto.payment;

import java.time.OffsetDateTime;

/** QR SePay để trả một hoá đơn phát sinh; hoá đơn không có hạn giữ chỗ nên chỉ có hạn của mã QR. */
public record BillPaymentQrResponse(String billId, String attemptId, String paymentCode, long amount,
        String bankCode, String accountNumber, String accountHolder, String transferContent,
        String qrImageUrl, OffsetDateTime qrExpiresAt, OffsetDateTime serverTime, String attemptStatus,
        String billStatus) {}
