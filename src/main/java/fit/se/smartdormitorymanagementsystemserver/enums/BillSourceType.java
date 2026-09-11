package fit.se.smartdormitorymanagementsystemserver.enums;

public enum BillSourceType {
    SUPPORT_MAINTENANCE_REQUEST,
    ROOM_CHECKOUT_REQUEST;

    public String toWireValue() {
        return this == SUPPORT_MAINTENANCE_REQUEST ? "supportMaintenanceRequest" : "roomCheckoutRequest";
    }
}
