package fit.se.smartdormitorymanagementsystemserver.enums;

/** Loại hồ sơ cư trú: vào ở mới, chuyển phòng, trả phòng. */
public enum ResidencyRecordType {
    NEW,
    ROOM_TRANSFER,
    CHECKOUT;

    /** Giá trị gửi qua API (dạng camelCase). */
    public String toWireValue() {
        return switch (this) {
            case NEW -> "new";
            case ROOM_TRANSFER -> "room_transfer";
            case CHECKOUT -> "checkout";
        };
    }
}
