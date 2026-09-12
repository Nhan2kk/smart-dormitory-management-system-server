package fit.se.smartdormitorymanagementsystemserver.enums;

public enum BillSourceType {
    SUPPORT_MAINTENANCE_REQUEST,
    ROOM_CHECKOUT_REQUEST,
    ROOM_TRANSFER_REQUEST;

    public String toWireValue() {
        return switch (this) {
            case SUPPORT_MAINTENANCE_REQUEST -> "supportMaintenanceRequest";
            case ROOM_CHECKOUT_REQUEST -> "roomCheckoutRequest";
            case ROOM_TRANSFER_REQUEST -> "roomTransferRequest";
        };
    }
}
