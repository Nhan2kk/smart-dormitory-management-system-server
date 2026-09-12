package fit.se.smartdormitorymanagementsystemserver.enums;

public enum RoomTransferStatus {
    /** Chờ BQL duyệt. */
    PENDING,
    /** Đã duyệt + kiểm tra tài sản xong nhưng còn hoá đơn tất toán (chênh lệch giá/đền bù) chưa
     * thanh toán — CHƯA đổi giường, giường đích đang ở trạng thái RESERVED. */
    AWAITING_SETTLEMENT,
    /** Hoàn tất — đã đổi giường (không có chênh lệch/đền bù, hoặc đã tất toán xong, hoặc BQL xác
     * nhận hoàn tất ngoài quy trình). */
    APPROVED,
    REJECTED,
    /** Quá hạn tất toán (settlementDueAt) mà vẫn còn hoá đơn chưa thanh toán — không đổi giường,
     * giường đích được nhả lại AVAILABLE. */
    EXPIRED
}
