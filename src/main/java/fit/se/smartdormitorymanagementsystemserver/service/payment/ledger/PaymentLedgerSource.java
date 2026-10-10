package fit.se.smartdormitorymanagementsystemserver.service.payment.ledger;

import java.util.List;

/** Một nguồn khoản thu của hệ thống; thêm loại khoản thu mới bằng cách thêm một nguồn mới. */
public interface PaymentLedgerSource {
    /** Mọi khoản thu (màn quản lý). */
    List<PaymentLedgerEntry> load();

    /** Khoản thu của một sinh viên (màn công nợ của sinh viên). */
    List<PaymentLedgerEntry> loadForStudent(String studentId);
}
