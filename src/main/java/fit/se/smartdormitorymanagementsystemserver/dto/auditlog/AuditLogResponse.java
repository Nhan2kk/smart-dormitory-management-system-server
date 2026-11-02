package fit.se.smartdormitorymanagementsystemserver.dto.auditlog;

import fit.se.smartdormitorymanagementsystemserver.models.AuditLog;
import java.time.Instant;
import java.util.Map;

/** Một dòng nhật ký thao tác. */
public record AuditLogResponse(
        String id,
        String requestId,
        String category,
        String action,
        String description,
        String outcome,
        String actorId,
        String actorUsername,
        String actorName,
        String actorRole,
        String targetType,
        String targetId,
        String targetName,
        Map<String, Object> beforeData,
        Map<String, Object> afterData,
        String httpMethod,
        String requestPath,
        String ipAddress,
        String userAgent,
        Map<String, Object> metadata,
        Instant occurredAt,
        int schemaVersion) {
    /** Tạo dữ liệu trả về từ AuditLog. */
    public static AuditLogResponse from(AuditLog log) {
        return new AuditLogResponse(
                log.getId(),
                log.getRequestId(),
                log.getCategory(),
                log.getAction(),
                log.getDescription(),
                log.getOutcome(),
                log.getActorId(),
                log.getActorUsername(),
                log.getActorName(),
                log.getActorRole(),
                log.getTargetType(),
                log.getTargetId(),
                log.getTargetName(),
                log.getBeforeData(),
                log.getAfterData(),
                log.getHttpMethod(),
                log.getRequestPath(),
                log.getIpAddress(),
                log.getUserAgent(),
                log.getMetadata(),
                log.getOccurredAt(),
                log.getSchemaVersion());
    }
}
