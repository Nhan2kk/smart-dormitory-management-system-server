package fit.se.smartdormitorymanagementsystemserver.enums;

public enum RoomCheckoutRequestType {
    /** Sinh viên tự gửi yêu cầu trả phòng. */
    NORMAL,
    /** Hệ thống tự tạo trước ngày kết thúc kỳ 14 ngày; không tự hết hạn khi quá ngày trả phòng. */
    TERM_END
}
