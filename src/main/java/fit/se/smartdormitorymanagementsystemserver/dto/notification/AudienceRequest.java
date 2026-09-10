package fit.se.smartdormitorymanagementsystemserver.dto.notification;

import fit.se.smartdormitorymanagementsystemserver.enums.NotificationAudienceType;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record AudienceRequest(
        @NotNull NotificationAudienceType type,
        List<String> targetIds) {
}
