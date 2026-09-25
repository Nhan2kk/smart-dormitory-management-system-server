package fit.se.smartdormitorymanagementsystemserver.enums;

public enum RoomCheckoutStatus {
    PENDING,
    /** Đã duyệt nhưng còn hoá đơn (đền bù, nợ cũ) sinh viên chưa thanh toán — chưa được coi là hoàn tất. */
    AWAITING_SETTLEMENT,
    /** Đã duyệt và hết ràng buộc tài chính. Giường vẫn giữ đến hết ngày trả phòng dự kiến (xem vacatedAt). */
    APPROVED,
    REJECTED
}
