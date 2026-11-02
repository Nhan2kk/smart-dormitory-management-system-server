package fit.se.smartdormitorymanagementsystemserver.enums;

/** Nguồn yêu cầu sửa chữa: sinh viên gửi hay phát hiện khi nhận phòng. */
public enum SupportMaintenanceSource {
    STUDENT_SUBMITTED,
    CHECK_IN;

    /** Giá trị gửi qua API (dạng camelCase). */
    public String toWireValue() {
        return this == STUDENT_SUBMITTED ? "student_submitted" : "check_in";
    }
}
