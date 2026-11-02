package fit.se.smartdormitorymanagementsystemserver.dto.notification;

/** Số người nhận, đã đọc, chưa đọc của thông báo. */
public record AnnouncementDeliveryStatsResponse(
        long recipientCount,
        long readCount,
        long unreadCount,
        long acknowledgedCount) {
}
