package fit.se.smartdormitorymanagementsystemserver.enums;

/** Loại hóa đơn: chi phí sửa chữa, quyết toán trả phòng, quyết toán chuyển phòng. */
public enum BillType {
    MAINTENANCE_COST,
    CHECKOUT_SETTLEMENT,
    ROOM_TRANSFER_SETTLEMENT;

    /** Giá trị gửi qua API (dạng camelCase). */
    public String toWireValue() {
        return switch (this) {
            case MAINTENANCE_COST -> "maintenanceCost";
            case CHECKOUT_SETTLEMENT -> "checkoutSettlement";
            case ROOM_TRANSFER_SETTLEMENT -> "roomTransferSettlement";
        };
    }
}
