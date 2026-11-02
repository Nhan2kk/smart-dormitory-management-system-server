package fit.se.smartdormitorymanagementsystemserver.enums;

/** Các bước xử lý yêu cầu trả phòng. */
public enum RoomCheckoutStatus {
    /** Sinh viên mới gửi, chờ BQL tiếp nhận. */
    PENDING,
    /** BQL đã tiếp nhận và chốt ngày kiểm tra phòng (inspectionDate). */
    INSPECTION_SCHEDULED,
    /** Đã kiểm tra tài sản, sinh viên không còn khoản phải nộp — chờ hoàn tiền & duyệt. */
    INSPECTED,
    /** Đã kiểm tra, sinh viên còn hoá đơn (đền bù, nợ cũ) chưa thanh toán — chặn duyệt. */
    AWAITING_SETTLEMENT,
    /** Đã duyệt. Giường vẫn giữ đến hết ngày trả phòng dự kiến (xem vacatedAt). */
    APPROVED,
    REJECTED,
    /** Quá hạn ngày trả phòng dự kiến mà BQL chưa tiếp nhận / kiểm tra. */
    EXPIRED
}
