package fit.se.smartdormitorymanagementsystemserver.enums;

/** Trạng thái đơn đăng ký ở KTX. */
public enum RegistrationStatus {
    PENDING_PAYMENT,
    PAID,
    /** Đăng ký thành công: tự chuyển ngay khi SePay xác nhận thanh toán, không có bước duyệt tay. */
    APPROVED,
    CANCELLED,
    EXPIRED,
    /** Sinh viên đã trả phòng xong — đăng ký không còn hiệu lực và không chặn đăng ký mới. */
    COMPLETED
}
