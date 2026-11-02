package fit.se.smartdormitorymanagementsystemserver.enums;

/** Loại sự cố cần sửa chữa (điện, nước, mạng, khóa cửa, thiết bị, khác). */
public enum SupportMaintenanceIssueType {
    ELECTRICAL,
    PLUMBING,
    INTERNET,
    DOOR_LOCK,
    APPLIANCE,
    OTHER;

    /** Giá trị gửi qua API (dạng camelCase). */
    public String toWireValue() {
        return switch (this) {
            case ELECTRICAL -> "electrical";
            case PLUMBING -> "plumbing";
            case INTERNET -> "internet";
            case DOOR_LOCK -> "doorLock";
            case APPLIANCE -> "appliance";
            case OTHER -> "other";
        };
    }

    /** Giá trị enum từ chuỗi API; chuỗi không hợp lệ thì báo lỗi. */
    public static SupportMaintenanceIssueType fromWireValue(String value) {
        return switch (value.trim()) {
            case "electrical" -> ELECTRICAL;
            case "plumbing" -> PLUMBING;
            case "internet" -> INTERNET;
            case "doorLock" -> DOOR_LOCK;
            case "appliance" -> APPLIANCE;
            case "other" -> OTHER;
            default -> throw new IllegalArgumentException("Invalid issue type: " + value);
        };
    }
}
