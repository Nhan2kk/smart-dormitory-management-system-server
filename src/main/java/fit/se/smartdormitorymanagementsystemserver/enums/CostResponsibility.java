package fit.se.smartdormitorymanagementsystemserver.enums;

public enum CostResponsibility {
    STUDENT,
    DORMITORY,
    NONE;

    public String toWireValue() {
        return switch (this) {
            case STUDENT -> "student";
            case DORMITORY -> "dormitory";
            case NONE -> "none";
        };
    }

    public static CostResponsibility fromWireValue(String value) {
        return switch (value.trim()) {
            case "student" -> STUDENT;
            case "dormitory" -> DORMITORY;
            case "none" -> NONE;
            default -> throw new IllegalArgumentException("Invalid cost responsibility: " + value);
        };
    }
}
