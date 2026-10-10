package fit.se.smartdormitorymanagementsystemserver.dto.payment;

/** Số giao dịch SePay thuộc hệ thống theo trạng thái đối soát. */
public record SepayReconciliationSummaryResponse(long total, long matched, long reviewRequired, long resolved) {}
