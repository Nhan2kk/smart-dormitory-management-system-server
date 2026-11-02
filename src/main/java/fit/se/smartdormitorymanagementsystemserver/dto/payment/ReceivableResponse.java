package fit.se.smartdormitorymanagementsystemserver.dto.payment;

import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.PaymentLedgerEntry;
import java.time.OffsetDateTime;

/** Một khoản phải thu (loại, số tiền, hạn, trạng thái). */
public record ReceivableResponse(
        String id,
        String sourceType,
        String code,
        String studentCode,
        String studentName,
        String room,
        String building,
        String chargeType,
        long amount,
        long collected,
        OffsetDateTime createdAt,
        OffsetDateTime dueDate,
        String status,
        OffsetDateTime paidAt) {

    /** Tạo khoản phải thu trả về từ một dòng sổ thu. */
    public static ReceivableResponse from(PaymentLedgerEntry entry) {
        return new ReceivableResponse(entry.id(), entry.sourceType(), entry.code(), entry.studentCode(),
                entry.studentName(), entry.room(), entry.building(), entry.chargeType(), entry.amount(),
                entry.paid() ? entry.amount() : 0, entry.createdAt(), entry.dueDate(),
                entry.status().toWireValue(), entry.paidAt());
    }
}
