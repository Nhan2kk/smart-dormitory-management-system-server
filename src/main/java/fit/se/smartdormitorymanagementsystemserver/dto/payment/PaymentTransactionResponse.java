package fit.se.smartdormitorymanagementsystemserver.dto.payment;

import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.PaymentLedgerEntry;
import java.time.OffsetDateTime;

/** Một khoản đã thanh toán: mã giao dịch SePay (hoặc mã khoản thu) và mã tham chiếu chuyển khoản. */
public record PaymentTransactionResponse(
        String id,
        String sourceType,
        String transactionCode,
        String referenceCode,
        OffsetDateTime paidAt,
        String chargeType,
        long amount,
        String method,
        String studentCode,
        String studentName,
        String room,
        String building) {

    /** Tạo giao dịch trả về từ một dòng sổ thu. */
    public static PaymentTransactionResponse from(PaymentLedgerEntry entry) {
        return new PaymentTransactionResponse(entry.id(), entry.sourceType(), entry.transactionCode(),
                entry.referenceCode(), entry.paidAt(), entry.chargeType(), entry.amount(), entry.method(),
                entry.studentCode(), entry.studentName(), entry.room(), entry.building());
    }
}
