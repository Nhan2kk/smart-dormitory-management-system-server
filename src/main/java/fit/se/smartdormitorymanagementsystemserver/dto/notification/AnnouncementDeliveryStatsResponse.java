package fit.se.smartdormitorymanagementsystemserver.dto.notification;

public record AnnouncementDeliveryStatsResponse(
        long recipientCount,
        long readCount,
        long unreadCount,
        long acknowledgedCount) {
}
