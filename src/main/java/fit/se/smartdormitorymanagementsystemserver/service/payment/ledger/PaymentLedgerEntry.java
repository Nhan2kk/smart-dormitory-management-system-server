package fit.se.smartdormitorymanagementsystemserver.service.payment.ledger;

import fit.se.smartdormitorymanagementsystemserver.enums.PaymentLedgerStatus;
import java.time.OffsetDateTime;

/**
 * Một khoản thu của hệ thống (phí đăng ký KTX hoặc hoá đơn phát sinh) đã chuẩn hoá về cùng dạng
 * để hiển thị chung ở tab Khoản phải thu và tab Giao dịch thanh toán.
 *
 * @param sourceType REGISTRATION hoặc BILL
 * @param chargeType registration, maintenanceCost, checkoutSettlement, roomTransferSettlement
 * @param method     transfer, cash, other; null khi chưa thanh toán
 */
public record PaymentLedgerEntry(
        String id,
        String sourceType,
        String code,
        String title,
        String studentId,
        String studentCode,
        String studentName,
        String room,
        String building,
        String chargeType,
        long amount,
        OffsetDateTime createdAt,
        OffsetDateTime dueDate,
        PaymentLedgerStatus status,
        OffsetDateTime paidAt,
        String method,
        String transactionCode,
        String referenceCode) {

    /** Khoản đã thu. */
    public boolean paid() {
        return status == PaymentLedgerStatus.PAID;
    }
}
