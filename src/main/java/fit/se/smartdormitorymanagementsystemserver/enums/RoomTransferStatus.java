package fit.se.smartdormitorymanagementsystemserver.enums;

import java.util.List;

/** Các bước xử lý yêu cầu chuyển phòng. */
public enum RoomTransferStatus {
    /** Sinh viên mới gửi (kèm ngày đề xuất kiểm tra phòng cũ), chờ BQL tiếp nhận. */
    PENDING,
    /** BQL đã tiếp nhận và chốt ngày kiểm tra tài sản phòng cũ (inspectionDate). */
    INSPECTION_SCHEDULED,
    /** Đã kiểm tra tài sản phòng cũ (ghi nhận hư hao/đền bù) — chờ BQL duyệt chuyển phòng. */
    INSPECTED,
    /** Đã duyệt + kiểm tra tài sản xong nhưng còn hoá đơn tất toán (chênh lệch giá/đền bù) chưa
     * thanh toán — CHƯA đổi giường, giường đích đang ở trạng thái RESERVED. */
    AWAITING_SETTLEMENT,
    /** Hoàn tất — đã đổi giường (không có chênh lệch/đền bù, hoặc đã tất toán xong, hoặc BQL xác
     * nhận hoàn tất ngoài quy trình). */
    APPROVED,
    REJECTED,
    /** Quá hạn tất toán (settlementDueAt) mà vẫn còn hoá đơn chưa thanh toán — không đổi giường,
     * giường đích được nhả lại AVAILABLE. */
    EXPIRED;

    /** Các trạng thái "đang chờ BQL xử lý" (chưa duyệt) — sinh viên chỉ có tối đa 1 yêu cầu ở nhóm này. */
    public static final List<RoomTransferStatus> AWAITING_PROCESSING = List.of(PENDING, INSPECTION_SCHEDULED, INSPECTED);
}
