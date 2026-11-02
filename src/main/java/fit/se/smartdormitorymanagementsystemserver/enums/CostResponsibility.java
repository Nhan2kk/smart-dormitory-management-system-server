package fit.se.smartdormitorymanagementsystemserver.enums;

/** Bên chịu chi phí sửa chữa: sinh viên, KTX hoặc không phát sinh. */
public enum CostResponsibility {
    STUDENT,
    DORMITORY,
    NONE;

    /** Giá trị gửi qua API (dạng camelCase). */
    public String toWireValue() {
        return switch (this) {
            case STUDENT -> "student";
            case DORMITORY -> "dormitory";
            case NONE -> "none";
        };
    }

    /** Giá trị enum từ chuỗi API; chuỗi không hợp lệ thì báo lỗi. */
    public static CostResponsibility fromWireValue(String value) {
        return switch (value.trim()) {
            case "student" -> STUDENT;
            case "dormitory" -> DORMITORY;
            case "none" -> NONE;
            default -> throw new IllegalArgumentException("Invalid cost responsibility: " + value);
        };
    }
}
