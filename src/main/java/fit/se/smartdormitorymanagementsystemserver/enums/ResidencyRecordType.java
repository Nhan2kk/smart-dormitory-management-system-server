package fit.se.smartdormitorymanagementsystemserver.enums;

public enum ResidencyRecordType {
    NEW,
    ROOM_TRANSFER,
    CHECKOUT;

    public String toWireValue() {
        return switch (this) {
            case NEW -> "new";
            case ROOM_TRANSFER -> "room_transfer";
            case CHECKOUT -> "checkout";
        };
    }
}
