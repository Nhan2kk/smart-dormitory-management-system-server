package fit.se.smartdormitorymanagementsystemserver.enums;

public enum HandoverIssueType {
    DAMAGED,
    MISSING,
    NOT_WORKING,
    ABNORMAL;

    public String toWireValue() {
        return switch (this) {
            case DAMAGED -> "damaged";
            case MISSING -> "missing";
            case NOT_WORKING -> "notWorking";
            case ABNORMAL -> "abnormal";
        };
    }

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
