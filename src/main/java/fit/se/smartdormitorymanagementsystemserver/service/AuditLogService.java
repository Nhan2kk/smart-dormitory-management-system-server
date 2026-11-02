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

/** Ghi và đọc nhật ký thao tác; lỗi ghi nhật ký không làm hỏng nghiệp vụ. */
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

    /** Tạo dịch vụ nhật ký. */
    public AuditLogService(AuditLogRepository repository, AuditDataNormalizer normalizer) {
        this.repository = repository;
        this.normalizer = normalizer;
    }

    /** 100 thao tác mới nhất. */
    public List<AuditLog> getLatest() {
        return repository.findTop100ByOrderByOccurredAtDesc();
    }

    /** 100 thay đổi phân quyền mới nhất. */
    public List<AuditLog> getLatestAccessControl() {
        return repository.findTop100ByCategoryOrderByOccurredAtDesc(ACCESS_CONTROL_CATEGORY);
    }

    /** Ghi thao tác thành công của người dùng hiện tại (kèm IP, request id, dữ liệu trước/sau). */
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

    /** Ghi thao tác thành công sau khi giao dịch commit (bỏ nếu giao dịch rollback). */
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

    /** Ghi thao tác thành công do hệ thống (tác vụ định kỳ) thực hiện. */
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

    /** Dựng bản ghi nhật ký thành công với người thực hiện, đối tượng và dữ liệu đã chuẩn hóa. */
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

    /** Request HTTP hiện tại; ngoài request thì null. */
    private HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    /** Lưu nhật ký; lỗi chỉ ghi log để không làm hỏng nghiệp vụ. */
    private void saveWithoutAffectingBusiness(AuditLog audit) {
        try {
            repository.save(audit);
        } catch (RuntimeException exception) {
            LOGGER.error("Cannot persist audit log {} after business transaction commit", audit.getId(), exception);
        }
    }

    /** Mã request từ header (hoặc sinh mới). */
    private String resolveRequestId() {
        HttpServletRequest request = currentRequest();
        if (request == null) return UUID.randomUUID().toString();
        String requestId = request.getHeader("X-Request-ID");
        return requestId == null || requestId.isBlank() ? UUID.randomUUID().toString() : limit(requestId, 100);
    }

    /** IP client, ưu tiên X-Forwarded-For khi đi qua proxy. */
    private String resolveClientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return limit(forwardedFor.split(",")[0].trim(), 100);
        }
        return limit(request.getRemoteAddr(), 100);
    }

    /** Cắt chuỗi theo độ dài tối đa. */
    private String limit(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
