package fit.se.smartdormitorymanagementsystemserver.enums;

public enum IssueLocation {
    ROOM,
    COMMON_AREA;

    public String toWireValue() {
        return this == ROOM ? "room" : "commonArea";
    }

    public static IssueLocation fromWireValue(String value) {
        return switch (value.trim()) {
            case "room" -> ROOM;
            case "commonArea" -> COMMON_AREA;
            default -> throw new IllegalArgumentException("Invalid issue location: " + value);
        };
    }
}
