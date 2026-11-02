package fit.se.smartdormitorymanagementsystemserver.enums;

/** Nghiệp vụ phát sinh hóa đơn: bảo trì, trả phòng, chuyển phòng. */
public enum BillSourceType {
    SUPPORT_MAINTENANCE_REQUEST,
    ROOM_CHECKOUT_REQUEST,
    ROOM_TRANSFER_REQUEST;

    /** Giá trị gửi qua API (dạng camelCase). */
    public String toWireValue() {
        return switch (this) {
            case SUPPORT_MAINTENANCE_REQUEST -> "supportMaintenanceRequest";
            case ROOM_CHECKOUT_REQUEST -> "roomCheckoutRequest";
            case ROOM_TRANSFER_REQUEST -> "roomTransferRequest";
        };
    }
}
