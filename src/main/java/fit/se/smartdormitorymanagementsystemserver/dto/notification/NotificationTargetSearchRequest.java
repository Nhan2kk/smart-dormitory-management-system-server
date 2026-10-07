package fit.se.smartdormitorymanagementsystemserver.dto.notification;

import fit.se.smartdormitorymanagementsystemserver.enums.NotificationAudienceType;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationRecipientGroup;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Tìm đối tượng nhận thông báo; {@code group} chỉ dùng khi {@code type = USERS}. */
public record NotificationTargetSearchRequest(
        @NotNull NotificationAudienceType type,
        @Size(max = 100) String keyword,
        NotificationRecipientGroup group) {
}
