package fit.se.smartdormitorymanagementsystemserver.dto.notification;

import fit.se.smartdormitorymanagementsystemserver.models.notification.Notify;
import java.time.Instant;

/** Một người nhận của thông báo và trạng thái đọc. */
public record NotifyDeliveryResponse(
        String notifyId,
        String recipientId,
        String recipientUsername,
        Instant readAt,
        Instant acknowledgedAt,
        Instant createdAt) {

    /** Tạo dữ liệu trả về từ Notify. */
    public static NotifyDeliveryResponse from(Notify value) {
        return new NotifyDeliveryResponse(
                value.getId(), value.getRecipientId(), value.getRecipientUsername(),
                value.getReadAt(), value.getAcknowledgedAt(), value.getCreatedAt());
    }
}
