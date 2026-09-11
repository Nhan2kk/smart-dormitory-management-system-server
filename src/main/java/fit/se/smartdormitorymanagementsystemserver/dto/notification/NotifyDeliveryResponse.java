package fit.se.smartdormitorymanagementsystemserver.dto.notification;

import fit.se.smartdormitorymanagementsystemserver.models.notification.Notify;
import java.time.Instant;

public record NotifyDeliveryResponse(
        String notifyId,
        String recipientId,
        String recipientUsername,
        Instant readAt,
        Instant acknowledgedAt,
        Instant createdAt) {

    public static NotifyDeliveryResponse from(Notify value) {
        return new NotifyDeliveryResponse(
                value.getId(), value.getRecipientId(), value.getRecipientUsername(),
                value.getReadAt(), value.getAcknowledgedAt(), value.getCreatedAt());
    }
}
