package fit.se.smartdormitorymanagementsystemserver.enums;

/** Vị trí sự cố bảo trì: trong phòng hay khu vực chung. */
public enum IssueLocation {
    ROOM,
    COMMON_AREA;

    /** Giá trị gửi qua API (dạng camelCase). */
    public String toWireValue() {
        return this == ROOM ? "room" : "commonArea";
    }

    /** Giá trị enum từ chuỗi API; chuỗi không hợp lệ thì báo lỗi. */
    public static IssueLocation fromWireValue(String value) {
        return switch (value.trim()) {
            case "room" -> ROOM;
            case "commonArea" -> COMMON_AREA;
            default -> throw new IllegalArgumentException("Invalid issue location: " + value);
        };
    }
}
