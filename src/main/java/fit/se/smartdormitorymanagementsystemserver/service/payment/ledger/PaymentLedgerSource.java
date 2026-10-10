package fit.se.smartdormitorymanagementsystemserver.service.payment.ledger;

import java.util.List;

/** Một nguồn khoản thu của hệ thống; thêm loại khoản thu mới bằng cách thêm một nguồn mới. */
public interface PaymentLedgerSource {
    List<PaymentLedgerEntry> load();
}
