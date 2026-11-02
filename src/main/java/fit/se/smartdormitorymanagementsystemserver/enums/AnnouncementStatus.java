package fit.se.smartdormitorymanagementsystemserver.enums;

/** Trạng thái thông báo chung: nháp, đã hẹn giờ, đang gửi, gửi lỗi, đã phát hành, hết hạn, đã hủy. */
public enum AnnouncementStatus {
    DRAFT,
    SCHEDULED,
    PUBLISHING,
    FAILED,
    PUBLISHED,
    EXPIRED,
    CANCELLED
}
