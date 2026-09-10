package fit.se.smartdormitorymanagementsystemserver.enums;

public enum SupportMaintenanceSource {
    STUDENT_SUBMITTED,
    CHECK_IN;

    public String toWireValue() {
        return this == STUDENT_SUBMITTED ? "student_submitted" : "check_in";
    }
}
