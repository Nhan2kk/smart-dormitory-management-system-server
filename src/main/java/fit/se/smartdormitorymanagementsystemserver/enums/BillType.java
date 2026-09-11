package fit.se.smartdormitorymanagementsystemserver.enums;

public enum BillType {
    MAINTENANCE_COST,
    CHECKOUT_SETTLEMENT;

    public String toWireValue() {
        return this == MAINTENANCE_COST ? "maintenanceCost" : "checkoutSettlement";
    }
}
