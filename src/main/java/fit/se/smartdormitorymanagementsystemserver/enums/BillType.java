package fit.se.smartdormitorymanagementsystemserver.enums;

public enum BillType {
    MAINTENANCE_COST,
    CHECKOUT_SETTLEMENT,
    ROOM_TRANSFER_SETTLEMENT;

    public String toWireValue() {
        return switch (this) {
            case MAINTENANCE_COST -> "maintenanceCost";
            case CHECKOUT_SETTLEMENT -> "checkoutSettlement";
            case ROOM_TRANSFER_SETTLEMENT -> "roomTransferSettlement";
        };
    }
}
