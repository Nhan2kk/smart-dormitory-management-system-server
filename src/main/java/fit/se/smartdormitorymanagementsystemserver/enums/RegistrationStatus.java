package fit.se.smartdormitorymanagementsystemserver.enums;

public enum RegistrationStatus {
    PENDING_PAYMENT,
    PAID,
    APPROVED,
    REJECTED,
    CANCELLED,
    EXPIRED,
    /** Sinh viên đã trả phòng xong — đăng ký không còn hiệu lực và không chặn đăng ký mới. */
    COMPLETED
}
