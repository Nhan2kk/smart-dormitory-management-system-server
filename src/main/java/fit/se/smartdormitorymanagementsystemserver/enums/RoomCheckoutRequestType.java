package fit.se.smartdormitorymanagementsystemserver.enums;

/** Loại yêu cầu trả phòng: sinh viên tự gửi hay hệ thống tạo khi hết kỳ. */
public enum RoomCheckoutRequestType {
    /** Sinh viên tự gửi yêu cầu trả phòng. */
    NORMAL,
    /** Hệ thống tự tạo trước ngày kết thúc kỳ 14 ngày; không tự hết hạn khi quá ngày trả phòng. */
    TERM_END
}
