package fit.se.smartdormitorymanagementsystemserver.dto.notification;

import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DirectNotifyRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 4000) String content,
        NotifyKind kind,
        NotificationPriority priority,
        @NotNull @Valid AudienceRequest audience,
        boolean requiresAcknowledgement,
        @Size(max = 500) String targetPath) {
}
