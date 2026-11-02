package fit.se.smartdormitorymanagementsystemserver.dto.notification;

import fit.se.smartdormitorymanagementsystemserver.enums.NotificationAudienceType;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Đối tượng nhận thông báo (toàn bộ, người cụ thể, theo tòa/tầng/phòng). */
public record AudienceRequest(
        @NotNull NotificationAudienceType type,
        List<String> targetIds) {
}
