package fit.se.smartdormitorymanagementsystemserver.dto.notification;

import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public record AnnouncementRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 10000) String content,
        @NotBlank @Size(max = 80) String type,
        NotifyKind kind,
        NotificationPriority priority,
        @NotNull @Valid AudienceRequest audience,
        boolean requiresAcknowledgement,
        List<@Valid AttachmentRequest> attachments,
        @Size(max = 500) String targetPath,
        Instant scheduledAt,
        Instant expiresAt) {
}
