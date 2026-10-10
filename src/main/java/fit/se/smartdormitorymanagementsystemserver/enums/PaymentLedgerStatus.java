package fit.se.smartdormitorymanagementsystemserver.enums;

import java.util.Locale;

/** Trạng thái một khoản phải thu trên màn quản lý thanh toán. */
public enum PaymentLedgerStatus {
    PAID,
    UNPAID,
    OVERDUE;

    public String toWireValue() {
        return name().toLowerCase(Locale.ROOT);
    }
}
