package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.models.AuditLog;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.AuditLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class AuditLogService {
    public static final String ACCESS_CONTROL_CATEGORY = "ACCESS_CONTROL";

    private final AuditLogRepository repository;
    private final HttpServletRequest request;

    public AuditLogService(AuditLogRepository repository, HttpServletRequest request) {
        this.repository = repository;
        this.request = request;
    }

    public List<AuditLog> getLatest() {
        return repository.findTop100ByOrderByOccurredAtDesc();
    }

    public AuditLog recordSuccess(
            String category,
            String action,
            String description,
            String targetType,
            String targetId,
            String targetName,
            Object beforeData,
            Object afterData,
            User actor,
            Map<String, Object> metadata) {
        AuditLog audit = new AuditLog();
        audit.setRequestId(resolveRequestId());
        audit.setCategory(category);
        audit.setAction(action);
        audit.setDescription(description);
        audit.setOutcome("SUCCESS");
        audit.setActorId(actor.getId());
        audit.setActorUsername(actor.getUsername());
        audit.setActorName(actor.getFullName());
        audit.setActorRole(actor.getRole().name());
        audit.setTargetType(targetType);
        audit.setTargetId(targetId);
        audit.setTargetName(targetName);
        audit.setBeforeData(beforeData);
        audit.setAfterData(afterData);
        audit.setHttpMethod(request.getMethod());
        audit.setRequestPath(request.getRequestURI());
        audit.setIpAddress(resolveClientIp());
        audit.setUserAgent(limit(request.getHeader("User-Agent"), 500));
        audit.setMetadata(metadata == null ? Map.of() : metadata);
        return repository.save(audit);
    }

    private String resolveRequestId() {
        String requestId = request.getHeader("X-Request-ID");
        return requestId == null || requestId.isBlank() ? UUID.randomUUID().toString() : limit(requestId, 100);
    }

    private String resolveClientIp() {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return limit(forwardedFor.split(",")[0].trim(), 100);
        }
        return limit(request.getRemoteAddr(), 100);
    }

    private String limit(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
