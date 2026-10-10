package fit.se.smartdormitorymanagementsystemserver.dto.payment;

/** Tổng hợp công nợ của sinh viên (VND). "Còn nợ" gồm cả khoản quá hạn. */
public record StudentDebtSummaryResponse(
        long outstandingAmount,
        long outstandingCount,
        long overdueAmount,
        long overdueCount,
        long dueSoonAmount,
        long dueSoonCount,
        long paidAmount,
        long paidCount,
        long paidThisYearAmount) {}
