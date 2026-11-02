package fit.se.smartdormitorymanagementsystemserver.enums;

import java.util.Locale;

/** Trạng thái một khoản phải thu trên màn quản lý thanh toán. */
public enum PaymentLedgerStatus {
    PAID,
    UNPAID,
    OVERDUE;

    /** Giá trị gửi qua API (chữ thường). */
    public String toWireValue() {
        return name().toLowerCase(Locale.ROOT);
    }
}
