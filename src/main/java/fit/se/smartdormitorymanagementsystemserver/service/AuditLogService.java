package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.models.AuditLog;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.AuditLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
public class AuditLogService {
    private static final Logger LOGGER = LoggerFactory.getLogger(AuditLogService.class);
    public static final String ACCESS_CONTROL_CATEGORY = "ACCESS_CONTROL";
    public static final String REGISTRATION_CATEGORY = "REGISTRATION";
    public static final String NOTIFICATION_CATEGORY = "NOTIFICATION";
    public static final String PAYMENT_CATEGORY = "PAYMENT";
    public static final String REFUND_CATEGORY = "REFUND";
    public static final String ROOM_CHECKOUT_CATEGORY = "ROOM_CHECKOUT";
    public static final String AI_MODEL_CATEGORY = "AI_MODEL";
    public static final String STUDENT_CATEGORY = "STUDENT";

    private final AuditLogRepository repository;
    private final AuditDataNormalizer normalizer;

    public AuditLogService(AuditLogRepository repository, AuditDataNormalizer normalizer) {
        this.repository = repository;
        this.normalizer = normalizer;
    }

    public List<AuditLog> getLatest() {
        return repository.findTop100ByOrderByOccurredAtDesc();
    }

    public List<AuditLog> getLatestAccessControl() {
        return repository.findTop100ByCategoryOrderByOccurredAtDesc(ACCESS_CONTROL_CATEGORY);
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
        AuditLog audit = buildSuccess(
                category, action, description, targetType, targetId, targetName,
                beforeData, afterData, actor, metadata);
        saveWithoutAffectingBusiness(audit);
        return audit;
    }

    public void recordSuccessAfterCommit(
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
        AuditLog audit = buildSuccess(
                category, action, description, targetType, targetId, targetName,
                beforeData, afterData, actor, metadata);
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    saveWithoutAffectingBusiness(audit);
                }
            });
            return;
        }
        repository.save(audit);
    }

    public AuditLog recordSystemSuccess(
            String category,
            String action,
            String description,
            String targetType,
            String targetId,
            String targetName,
            Object beforeData,
            Object afterData,
            Map<String, Object> metadata) {
        AuditLog audit = buildSuccess(
                category, action, description, targetType, targetId, targetName,
                beforeData, afterData, null, metadata);
        saveWithoutAffectingBusiness(audit);
        return audit;
    }

    private AuditLog buildSuccess(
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
        if (actor == null) {
            audit.setActorId("SYSTEM");
            audit.setActorUsername("system");
            audit.setActorName("Hệ thống");
            audit.setActorRole("SYSTEM");
        } else {
            audit.setActorId(actor.getId());
            audit.setActorUsername(actor.getUsername());
            audit.setActorName(actor.getFullName());
            audit.setActorRole(actor.getRole().name());
        }
        audit.setTargetType(targetType);
        audit.setTargetId(targetId);
        audit.setTargetName(targetName);
        // Lưu dạng JSON thuần (không kèm tên lớp Java) để đổi DTO sau này không làm hỏng nhật ký cũ.
        audit.setBeforeData(normalizer.toMap(beforeData));
        audit.setAfterData(normalizer.toMap(afterData));
        HttpServletRequest request = currentRequest();
        if (request != null) {
            audit.setHttpMethod(request.getMethod());
            audit.setRequestPath(request.getRequestURI());
            audit.setIpAddress(resolveClientIp(request));
            audit.setUserAgent(limit(request.getHeader("User-Agent"), 500));
        } else {
            audit.setHttpMethod("SYSTEM");
        }
        audit.setMetadata(metadata == null ? Map.of() : normalizer.toMap(metadata));
        return audit;
    }

    private HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    private void saveWithoutAffectingBusiness(AuditLog audit) {
        try {
            repository.save(audit);
        } catch (RuntimeException exception) {
            LOGGER.error("Cannot persist audit log {} after business transaction commit", audit.getId(), exception);
        }
    }

    private String resolveRequestId() {
        HttpServletRequest request = currentRequest();
        if (request == null) return UUID.randomUUID().toString();
        String requestId = request.getHeader("X-Request-ID");
        return requestId == null || requestId.isBlank() ? UUID.randomUUID().toString() : limit(requestId, 100);
    }

    private String resolveClientIp(HttpServletRequest request) {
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
