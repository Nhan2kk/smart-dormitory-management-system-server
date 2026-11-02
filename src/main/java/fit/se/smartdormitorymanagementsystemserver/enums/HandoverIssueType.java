package fit.se.smartdormitorymanagementsystemserver.enums;

/** Loại vấn đề của tài sản khi bàn giao: hư, mất, không hoạt động, bất thường. */
public enum HandoverIssueType {
    DAMAGED,
    MISSING,
    NOT_WORKING,
    ABNORMAL;

    /** Giá trị gửi qua API (dạng camelCase). */
    public String toWireValue() {
        return switch (this) {
            case DAMAGED -> "damaged";
            case MISSING -> "missing";
            case NOT_WORKING -> "notWorking";
            case ABNORMAL -> "abnormal";
        };
    }

    /** Giá trị enum từ chuỗi API; chuỗi không hợp lệ thì báo lỗi. */
    public static HandoverIssueType fromWireValue(String value) {
        return switch (value.trim()) {
            case "damaged" -> DAMAGED;
            case "missing" -> MISSING;
            case "notWorking" -> NOT_WORKING;
            case "abnormal" -> ABNORMAL;
            default -> throw new IllegalArgumentException("Invalid issue type: " + value);
        };
    }
}
