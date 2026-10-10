package fit.se.smartdormitorymanagementsystemserver.dto.payment;

/** Số khoản phải thu theo trạng thái và tổng tiền đã thu / còn phải thu (VND). */
public record ReceivableSummaryResponse(
        long total,
        long paid,
        long unpaid,
        long overdue,
        long collectedAmount,
        long outstandingAmount) {}
