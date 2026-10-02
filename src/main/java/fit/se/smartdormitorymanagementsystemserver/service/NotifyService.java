package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.DirectNotifyRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotifyDispatchResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotifyResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifySourceType;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.notification.Notify;
import fit.se.smartdormitorymanagementsystemserver.repository.NotifyRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.BulkOperations;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class NotifyService {
    private static final Logger log = LoggerFactory.getLogger(NotifyService.class);
    private static final int BATCH_SIZE = 500;

    private final NotifyRepository notifyRepository;
    private final MongoTemplate mongoTemplate;
    private final SimpMessagingTemplate messagingTemplate;
    private final NotificationAudienceResolver audienceResolver;
    private final CurrentUserService currentUserService;
    private final AuditLogService auditLogService;

    public NotifyService(
            NotifyRepository notifyRepository,
            MongoTemplate mongoTemplate,
            SimpMessagingTemplate messagingTemplate,
            NotificationAudienceResolver audienceResolver,
            CurrentUserService currentUserService,
            AuditLogService auditLogService) {
        this.notifyRepository = notifyRepository;
        this.mongoTemplate = mongoTemplate;
        this.messagingTemplate = messagingTemplate;
        this.audienceResolver = audienceResolver;
        this.currentUserService = currentUserService;
        this.auditLogService = auditLogService;
    }

    public NotifyDispatchResponse createDirect(DirectNotifyRequest request) {
        User creator = currentUserService.requireCurrentUser();
        requireManager(creator);
        String sourceId = UUID.randomUUID().toString();
        List<User> recipients = audienceResolver.resolve(request.audience());
        distribute(
                NotifySourceType.MANUAL, sourceId, request.title().trim(), request.content().trim(),
                defaultKind(request.kind()), defaultPriority(request.priority()), normalize(request.targetPath()),
                request.requiresAcknowledgement(), creator.getId(), creator.getFullName(), recipients);
        auditLogService.recordSuccess(
                AuditLogService.NOTIFICATION_CATEGORY,
                "GUI_THONG_BAO_TRUC_TIEP",
                "Gửi thông báo trực tiếp",
                "NOTIFICATION_DISPATCH",
                sourceId,
                request.title().trim(),
                null,
                Map.of("recipientCount", recipients.size()),
                creator,
                Map.of(
                        "audienceType", request.audience().type().name(),
                        "kind", defaultKind(request.kind()).name(),
                        "priority", defaultPriority(request.priority()).name(),
                        "requiresAcknowledgement", request.requiresAcknowledgement()));
        return new NotifyDispatchResponse(sourceId, recipients.size());
    }

    public void distributeAnnouncement(
            String announcementId,
            String title,
            String content,
            NotifyKind kind,
            NotificationPriority priority,
            String targetPath,
            boolean requiresAcknowledgement,
            String createdById,
            String createdByName,
            List<User> recipients) {
        distribute(
                NotifySourceType.ANNOUNCEMENT, announcementId, title, content, kind, priority,
                targetPath, requiresAcknowledgement, createdById, createdByName, recipients);
    }

    public NotifyDispatchResponse createSystemNotify(
            String eventId,
            String title,
            String content,
            NotifyKind kind,
            NotificationPriority priority,
            String targetPath,
            boolean requiresAcknowledgement,
            List<User> recipients) {
        if (eventId == null || eventId.isBlank()) {
            throw new IllegalArgumentException("eventId không được để trống");
        }
        distribute(
                NotifySourceType.SYSTEM, eventId, title, content, defaultKind(kind),
                defaultPriority(priority), targetPath, requiresAcknowledgement, null, null, recipients);
        return new NotifyDispatchResponse(eventId, recipients.size());
    }

    public PageResponse<NotifyResponse> getMyNotifies(int page, int size) {
        validatePage(page, size);
        User user = currentUserService.requireCurrentUser();
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(notifyRepository.findByRecipientId(user.getId(), pageable).map(NotifyResponse::from));
    }

    public long getMyUnreadCount() {
        return notifyRepository.countByRecipientIdAndReadAtIsNull(currentUserService.requireCurrentUser().getId());
    }

    public NotifyResponse markAsRead(String id) {
        User user = currentUserService.requireCurrentUser();
        Notify notify = findOwned(id, user.getId());
        if (notify.getReadAt() == null) {
            notify.setReadAt(Instant.now());
            notify = notifyRepository.save(notify);
        }
        return NotifyResponse.from(notify);
    }

    public long markAllAsRead() {
        User user = currentUserService.requireCurrentUser();
        Query query = Query.query(Criteria.where("recipientId").is(user.getId()).and("readAt").is(null));
        return mongoTemplate.updateMulti(query, new Update().set("readAt", Instant.now()), Notify.class)
                .getModifiedCount();
    }

    public NotifyResponse acknowledge(String id) {
        User user = currentUserService.requireCurrentUser();
        Notify notify = findOwned(id, user.getId());
        if (!notify.isRequiresAcknowledgement()) {
            throw new ApiException(HttpStatus.CONFLICT, "Notify này không yêu cầu xác nhận đã biết");
        }
        Instant now = Instant.now();
        if (notify.getReadAt() == null) {
            notify.setReadAt(now);
        }
        if (notify.getAcknowledgedAt() == null) {
            notify.setAcknowledgedAt(now);
        }
        return NotifyResponse.from(notifyRepository.save(notify));
    }

    private void distribute(
            NotifySourceType sourceType,
            String sourceId,
            String title,
            String content,
            NotifyKind kind,
            NotificationPriority priority,
            String targetPath,
            boolean requiresAcknowledgement,
            String createdById,
            String createdByName,
            List<User> recipients) {
        Instant now = Instant.now();
        List<Notify> notifies = recipients.stream()
                .map(user -> buildNotify(
                        sourceType, sourceId, title, content, kind, priority, targetPath,
                        requiresAcknowledgement, createdById, createdByName, user, now))
                .toList();

        for (int start = 0; start < notifies.size(); start += BATCH_SIZE) {
            List<Notify> batch = notifies.subList(start, Math.min(start + BATCH_SIZE, notifies.size()));
            upsertBatch(batch);
        }
        for (Notify notify : notifies) {
            try {
                messagingTemplate.convertAndSendToUser(
                        notify.getRecipientUsername(), "/queue/notifies", NotifyResponse.from(notify));
            } catch (Exception exception) {
                log.warn("Cannot push notification {} to {}", notify.getId(), notify.getRecipientId(), exception);
            }
        }
    }

    private void upsertBatch(List<Notify> batch) {
        BulkOperations operations = mongoTemplate.bulkOps(BulkOperations.BulkMode.UNORDERED, Notify.class);
        for (Notify notify : batch) {
            Query query = Query.query(Criteria.where("_id").is(notify.getId()));
            Update update = new Update()
                    .setOnInsert("recipientId", notify.getRecipientId())
                    .setOnInsert("recipientUsername", notify.getRecipientUsername())
                    .setOnInsert("title", notify.getTitle())
                    .setOnInsert("content", notify.getContent())
                    .setOnInsert("kind", notify.getKind())
                    .setOnInsert("priority", notify.getPriority())
                    .setOnInsert("sourceType", notify.getSourceType())
                    .setOnInsert("sourceId", notify.getSourceId())
                    .setOnInsert("createdById", notify.getCreatedById())
                    .setOnInsert("createdByName", notify.getCreatedByName())
                    .setOnInsert("targetPath", notify.getTargetPath())
                    .setOnInsert("requiresAcknowledgement", notify.isRequiresAcknowledgement())
                    .setOnInsert("createdAt", notify.getCreatedAt());
            operations.upsert(query, update);
        }
        operations.execute();
    }

    private Notify buildNotify(
            NotifySourceType sourceType,
            String sourceId,
            String title,
            String content,
            NotifyKind kind,
            NotificationPriority priority,
            String targetPath,
            boolean requiresAcknowledgement,
            String createdById,
            String createdByName,
            User recipient,
            Instant now) {
        Notify notify = new Notify();
        String stableKey = sourceType + ":" + sourceId + ":" + recipient.getId();
        notify.setId(UUID.nameUUIDFromBytes(stableKey.getBytes(StandardCharsets.UTF_8)).toString());
        notify.setRecipientId(recipient.getId());
        notify.setRecipientUsername(recipient.getUsername());
        notify.setTitle(title);
        notify.setContent(content);
        notify.setKind(kind);
        notify.setPriority(priority);
        notify.setSourceType(sourceType);
        notify.setSourceId(sourceId);
        notify.setCreatedById(createdById);
        notify.setCreatedByName(createdByName);
        notify.setTargetPath(targetPath);
        notify.setRequiresAcknowledgement(requiresAcknowledgement);
        notify.setCreatedAt(now);
        return notify;
    }

    private Notify findOwned(String id, String userId) {
        return notifyRepository.findByIdAndRecipientId(id, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy notify"));
    }

    private void requireManager(User user) {
        if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.EMPLOYEE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Chỉ admin hoặc nhân viên được tạo notify");
        }
    }

    private NotifyKind defaultKind(NotifyKind kind) {
        return kind == null ? NotifyKind.INFO : kind;
    }

    private NotificationPriority defaultPriority(NotificationPriority priority) {
        return priority == null ? NotificationPriority.NORMAL : priority;
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải từ 1 đến 100");
        }
    }
}
