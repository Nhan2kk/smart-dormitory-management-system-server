package fit.se.smartdormitorymanagementsystemserver.dto.payment;

import java.time.OffsetDateTime;

/** Đẩy qua /user/queue/bill-payments khi hoá đơn được xác nhận đã thanh toán. */
public record BillPaymentEvent(String billId, String attemptId, String status, String billStatus,
        OffsetDateTime paidAt, long amount) {}
