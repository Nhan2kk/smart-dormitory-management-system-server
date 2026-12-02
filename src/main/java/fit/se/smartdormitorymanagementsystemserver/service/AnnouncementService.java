package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AnnouncementDeliveryStatsResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AnnouncementRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AnnouncementResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AttachmentRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AudienceRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotifyDeliveryResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.AnnouncementRecurrence;
import fit.se.smartdormitorymanagementsystemserver.enums.AnnouncementStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifySourceType;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.notification.Announcement;
import fit.se.smartdormitorymanagementsystemserver.models.notification.NotificationAttachment;
import fit.se.smartdormitorymanagementsystemserver.models.notification.NotificationAudience;
import fit.se.smartdormitorymanagementsystemserver.repository.AnnouncementRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.NotifyRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** Quản lý thông báo chung: soạn, hẹn giờ, phát hành, hủy và thống kê gửi. */
@Service
public class AnnouncementService {
    private static final Logger LOGGER = LoggerFactory.getLogger(AnnouncementService.class);
    /** Khóa cột bảng quản lý thông báo được phép sắp xếp, ánh xạ sang trường lưu trữ. */
    private static final Map<String, String> ANNOUNCEMENT_SORT = Map.of(
            "code", "code",
            "title", "title",
            "audience", "audience",
            "sendAt", "publishedAt",
            "sender", "createdByName",
            "status", "status");
    private static final DateTimeFormatter CODE_DATE =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final AnnouncementRepository announcementRepository;
    private final NotificationAudienceResolver audienceResolver;
    private final NotifyService notifyService;
    private final NotifyRepository notifyRepository;
    private final CurrentUserService currentUserService;
    private final AuditLogService auditLogService;

    /** Tạo dịch vụ thông báo chung. */
    public AnnouncementService(
            AnnouncementRepository announcementRepository,
            NotificationAudienceResolver audienceResolver,
            NotifyService notifyService,
            NotifyRepository notifyRepository,
            CurrentUserService currentUserService,
            AuditLogService auditLogService) {
        this.announcementRepository = announcementRepository;
        this.audienceResolver = audienceResolver;
        this.notifyService = notifyService;
        this.notifyRepository = notifyRepository;
        this.currentUserService = currentUserService;
        this.auditLogService = auditLogService;
    }

    /** Tạo thông báo nháp hoặc hẹn giờ; ghi nhật ký. */
    public AnnouncementResponse create(AnnouncementRequest request) {
        User creator = requireManager();
        validateTimes(request.scheduledAt(), request.expiresAt());
        validateRecurrence(request);
        Instant now = Instant.now();
        Announcement announcement = new Announcement();
        announcement.setCode("ANN-" + CODE_DATE.format(now) + "-"
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT));
        announcement.setStatus(AnnouncementStatus.DRAFT);
        announcement.setCreatedById(creator.getId());
        announcement.setCreatedByName(creator.getFullName());
        announcement.setCreatedByRole(creator.getRole().name());
        announcement.setCreatedAt(now);
        applyRequest(announcement, request);
        Announcement saved = announcementRepository.save(announcement);
        auditAnnouncement("TAO_THONG_BAO", "Tạo thông báo", saved, null, creator);
        return AnnouncementResponse.from(saved);
    }

    /** Sửa thông báo chưa phát hành; ghi nhật ký. */
    public AnnouncementResponse update(String id, AnnouncementRequest request) {
        User actor = requireManager();
        validateTimes(request.scheduledAt(), request.expiresAt());
        validateRecurrence(request);
        Announcement announcement = findOrThrow(id);
        if (announcement.getStatus() != AnnouncementStatus.DRAFT
                && announcement.getStatus() != AnnouncementStatus.SCHEDULED) {
            throw new ApiException(HttpStatus.CONFLICT, "Chỉ được sửa thông báo nháp hoặc đang lên lịch");
        }
        Map<String, Object> beforeData = announcementState(announcement);
        applyRequest(announcement, request);
        if (announcement.getStatus() == AnnouncementStatus.SCHEDULED && request.scheduledAt() == null) {
            announcement.setStatus(AnnouncementStatus.DRAFT);
        }
        Announcement saved = announcementRepository.save(announcement);
        auditAnnouncement("CAP_NHAT_THONG_BAO", "Cập nhật thông báo", saved, beforeData, actor);
        return AnnouncementResponse.from(saved);
    }

    /** Phát hành ngay: gửi tới mọi người nhận thuộc đối tượng; ghi nhật ký. */
    public AnnouncementResponse publish(String id) {
        User actor = requireManager();
        Announcement announcement = findOrThrow(id);
        if (announcement.getStatus() != AnnouncementStatus.DRAFT
                && announcement.getStatus() != AnnouncementStatus.SCHEDULED
                && announcement.getStatus() != AnnouncementStatus.FAILED) {
            throw new ApiException(HttpStatus.CONFLICT, "Thông báo không còn ở trạng thái có thể phát hành");
        }
        Instant now = Instant.now();
        Map<String, Object> beforeData = announcementState(announcement);
        if (announcement.getScheduledAt() != null && announcement.getScheduledAt().isAfter(now)) {
            announcement.setStatus(AnnouncementStatus.SCHEDULED);
            announcement.setUpdatedAt(now);
            Announcement saved = announcementRepository.save(announcement);
            auditAnnouncement("LEN_LICH_THONG_BAO", "Lên lịch phát hành thông báo", saved, beforeData, actor);
            return AnnouncementResponse.from(saved);
        }
        try {
            claimAndDistribute(announcement);
        } catch (OptimisticLockingFailureException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "Thông báo đang được phát hành bởi thao tác khác");
        }
        Announcement saved = findOrThrow(id);
        auditAnnouncement("PHAT_HANH_THONG_BAO", "Phát hành thông báo", saved, beforeData, actor);
        return AnnouncementResponse.from(saved);
    }

    /** Hủy thông báo chưa phát hành; ghi nhật ký. */
    public AnnouncementResponse cancel(String id) {
        User actor = requireManager();
        Announcement announcement = findOrThrow(id);
        if (announcement.getStatus() != AnnouncementStatus.DRAFT
                && announcement.getStatus() != AnnouncementStatus.SCHEDULED) {
            throw new ApiException(HttpStatus.CONFLICT, "Chỉ được hủy thông báo nháp hoặc đang lên lịch");
        }
        Map<String, Object> beforeData = announcementState(announcement);
        announcement.setStatus(AnnouncementStatus.CANCELLED);
        announcement.setNextRunAt(null);
        announcement.setUpdatedAt(Instant.now());
        Announcement saved = announcementRepository.save(announcement);
        auditAnnouncement("HUY_THONG_BAO", "Hủy thông báo", saved, beforeData, actor);
        return AnnouncementResponse.from(saved);
    }

    /** Dừng lặp lại: bỏ các lần gửi sau, giữ nguyên các lần đã gửi; ghi nhật ký. */
    public AnnouncementResponse stopRecurrence(String id) {
        User actor = requireManager();
        Announcement announcement = findOrThrow(id);
        if (!isRecurring(announcement)) {
            throw new ApiException(HttpStatus.CONFLICT, "Thông báo này không lặp lại");
        }
        Map<String, Object> beforeData = announcementState(announcement);
        announcement.setRecurrence(AnnouncementRecurrence.NONE);
        announcement.setNextRunAt(null);
        announcement.setUpdatedAt(Instant.now());
        Announcement saved = announcementRepository.save(announcement);
        auditAnnouncement("DUNG_LAP_THONG_BAO", "Dừng lặp lại thông báo", saved, beforeData, actor);
        return AnnouncementResponse.from(saved);
    }

    /** Chi tiết thông báo. */
    public AnnouncementResponse getById(String id) {
        requireManager();
        return AnnouncementResponse.from(findOrThrow(id));
    }

    /** Danh sách thông báo theo trạng thái; mặc định mới nhất trước, sắp xếp theo cột bảng nếu có. */
    public PageResponse<AnnouncementResponse> getAll(
            int page, int size, String statusValue, String sortBy, String sortDirection) {
        requireManager();
        validatePage(page, size);
        var pageable = PageRequest.of(page, size, ListSort.resolve(sortBy, sortDirection, ANNOUNCEMENT_SORT,
                Sort.by(Sort.Direction.DESC, "createdAt")));
        if (statusValue == null || statusValue.isBlank() || statusValue.equalsIgnoreCase("all")) {
            return PageResponse.from(announcementRepository.findAll(pageable).map(AnnouncementResponse::from));
        }
        AnnouncementStatus status;
        try {
            status = AnnouncementStatus.valueOf(statusValue.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trạng thái thông báo không hợp lệ");
        }
        return PageResponse.from(
                announcementRepository.findByStatus(status, pageable).map(AnnouncementResponse::from));
    }

    /** Số người nhận, đã đọc, chưa đọc. */
    public AnnouncementDeliveryStatsResponse getDeliveryStats(String id) {
        requireManager();
        findOrThrow(id);
        long recipients = notifyRepository.countBySourceTypeAndSourceId(NotifySourceType.ANNOUNCEMENT, id);
        long read = notifyRepository.countBySourceTypeAndSourceIdAndReadAtIsNotNull(
                NotifySourceType.ANNOUNCEMENT, id);
        long acknowledged = notifyRepository.countBySourceTypeAndSourceIdAndAcknowledgedAtIsNotNull(
                NotifySourceType.ANNOUNCEMENT, id);
        return new AnnouncementDeliveryStatsResponse(recipients, read, recipients - read, acknowledged);
    }

    /** Người nhận đã gửi kèm trạng thái đọc. */
    public PageResponse<NotifyDeliveryResponse> getDeliveries(String id, int page, int size) {
        requireManager();
        findOrThrow(id);
        validatePage(page, size);
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(notifyRepository
                .findBySourceTypeAndSourceId(NotifySourceType.ANNOUNCEMENT, id, pageable)
                .map(NotifyDeliveryResponse::from));
    }

    /** Định kỳ: phát hành thông báo tới giờ hẹn và chuyển thông báo hết hạn. */
    @Scheduled(fixedDelayString = "${app.notification.scheduler-delay-ms:30000}")
    public void processSchedules() {
        Instant now = Instant.now();
        for (Announcement announcement : announcementRepository.findByStatusAndScheduledAtLessThanEqual(
                AnnouncementStatus.SCHEDULED, now)) {
            try {
                Map<String, Object> beforeData = announcementState(announcement);
                claimAndDistribute(announcement);
                auditSystemAnnouncement(
                        "PHAT_HANH_THONG_BAO_TU_DONG",
                        "Hệ thống phát hành thông báo theo lịch",
                        findOrThrow(announcement.getId()),
                        beforeData);
            } catch (OptimisticLockingFailureException exception) {
                LOGGER.debug("Announcement {} is being published by another instance", announcement.getId());
            } catch (ApiException exception) {
                // Lỗi nghiệp vụ (phạm vi không còn người nhận, đối tượng đã bị xóa...) không tự hết khi
                // thử lại: chuyển FAILED để người gửi sửa và phát hành lại, thay vì lặp mỗi 30 giây.
                LOGGER.warn("Scheduled announcement {} failed: {}", announcement.getId(), exception.getMessage());
                markScheduledFailed(announcement);
            } catch (Exception exception) {
                LOGGER.error("Cannot publish scheduled announcement {}", announcement.getId(), exception);
            }
        }
        for (Announcement announcement : announcementRepository.findByStatus(AnnouncementStatus.PUBLISHING)) {
            try {
                Map<String, Object> beforeData = announcementState(announcement);
                distributeClaimed(
                        announcement,
                        audienceResolver.resolveSnapshot(announcement.getResolvedRecipientIds()));
                auditSystemAnnouncement(
                        "KHOI_PHUC_PHAT_HANH_THONG_BAO",
                        "Hệ thống khôi phục phát hành thông báo",
                        findOrThrow(announcement.getId()),
                        beforeData);
            } catch (Exception exception) {
                LOGGER.error("Cannot recover publishing announcement {}", announcement.getId(), exception);
                announcement.setPublishFailures(announcement.getPublishFailures() + 1);
                if (announcement.getPublishFailures() >= 5) {
                    announcement.setStatus(AnnouncementStatus.FAILED);
                    LOGGER.error("Announcement {} requires manual retry after five failures", announcement.getId());
                }
                announcement.setUpdatedAt(Instant.now());
                try {
                    announcementRepository.save(announcement);
                } catch (OptimisticLockingFailureException concurrentUpdate) {
                    LOGGER.debug("Announcement {} was updated concurrently", announcement.getId());
                }
            }
        }
        for (Announcement template : announcementRepository.findByNextRunAtLessThanEqual(now)) {
            try {
                sendNextOccurrence(template, now);
            } catch (OptimisticLockingFailureException exception) {
                LOGGER.debug("Recurring announcement {} is handled by another instance", template.getId());
            } catch (Exception exception) {
                LOGGER.error("Cannot send recurring announcement {}", template.getId(), exception);
            }
        }
        for (Announcement announcement : announcementRepository.findByStatusAndExpiresAtLessThanEqual(
                AnnouncementStatus.PUBLISHED, now)) {
            announcement.setStatus(AnnouncementStatus.EXPIRED);
            announcement.setUpdatedAt(now);
            try {
                announcementRepository.save(announcement);
            } catch (OptimisticLockingFailureException exception) {
                LOGGER.debug("Announcement {} was updated concurrently", announcement.getId());
            }
        }
    }

    /** Đánh dấu thông báo hẹn giờ phát hành lỗi và ghi nhật ký hệ thống. */
    private void markScheduledFailed(Announcement announcement) {
        Map<String, Object> beforeData = announcementState(announcement);
        announcement.setStatus(AnnouncementStatus.FAILED);
        announcement.setUpdatedAt(Instant.now());
        try {
            Announcement saved = announcementRepository.save(announcement);
            auditSystemAnnouncement(
                    "PHAT_HANH_THONG_BAO_THAT_BAI",
                    "Thông báo theo lịch không phát hành được",
                    saved,
                    beforeData);
        } catch (OptimisticLockingFailureException concurrentUpdate) {
            LOGGER.debug("Announcement {} was updated concurrently", announcement.getId());
        }
    }

    /** Nhận quyền phát hành (chống chạy trùng) rồi gửi tới người nhận. */
    private void claimAndDistribute(Announcement announcement) {
        AudienceRequest audience = new AudienceRequest(
                announcement.getAudience().getType(), announcement.getAudience().getTargetIds());
        List<User> recipients = audienceResolver.resolve(audience);
        announcement.setResolvedRecipientIds(recipients.stream().map(User::getId).toList());
        announcement.setRecipientCount(recipients.size());
        announcement.setStatus(AnnouncementStatus.PUBLISHING);
        announcement.setUpdatedAt(Instant.now());
        announcement = announcementRepository.save(announcement);
        distributeClaimed(announcement, recipients);
    }

    /** Gửi thông báo tới danh sách người nhận và đánh dấu đã phát hành. */
    private void distributeClaimed(Announcement announcement, List<User> recipients) {
        notifyService.distributeAnnouncement(
                announcement.getId(), announcement.getTitle(), announcement.getContent(),
                announcement.getKind(), announcement.getPriority(), announcement.getTargetPath(),
                announcement.isRequiresAcknowledgement(), announcement.getCreatedById(),
                announcement.getCreatedByName(), recipients);

        Instant now = Instant.now();
        announcement.setStatus(
                announcement.getExpiresAt() != null && !announcement.getExpiresAt().isAfter(now)
                        ? AnnouncementStatus.EXPIRED
                        : AnnouncementStatus.PUBLISHED);
        if (announcement.getPublishedAt() == null) {
            announcement.setPublishedAt(now);
        }
        if (isRecurring(announcement) && announcement.getRecurrenceAnchorAt() == null) {
            // Lần gửi đầu là mốc: theo giờ hẹn nếu có, không thì lúc phát hành.
            Instant anchor = announcement.getScheduledAt() != null ? announcement.getScheduledAt() : now;
            announcement.setRecurrenceAnchorAt(anchor);
            announcement.setRecurrenceRunCount(1);
            announcement.setNextRunAt(planOf(announcement).occurrence(1));
        }
        announcement.setPublishFailures(0);
        announcement.setUpdatedAt(now);
        announcementRepository.save(announcement);
    }

    /**
     * Gửi lần lặp đã tới hạn của thông báo gốc: nhận lượt (khóa lạc quan qua @Version), dời lịch sang lần sau rồi
     * tạo bản gửi mới. Server tắt qua nhiều kỳ thì chỉ gửi bù một lần gần nhất, không dồn nhiều lần.
     */
    private void sendNextOccurrence(Announcement template, Instant now) {
        if (!isRecurring(template) || template.getStatus() == AnnouncementStatus.CANCELLED) {
            template.setNextRunAt(null);
            announcementRepository.save(template);
            return;
        }
        AnnouncementRecurrencePlan plan = planOf(template);
        long index = template.getRecurrenceRunCount();
        Instant due = plan.occurrence(index);
        while (due != null) {
            Instant following = plan.occurrence(index + 1);
            if (following == null || following.isAfter(now)) break;
            index++;
            due = following;
        }
        Map<String, Object> beforeData = announcementState(template);
        template.setRecurrenceRunCount(index + 1);
        template.setNextRunAt(due == null ? null : plan.occurrence(index + 1));
        template.setUpdatedAt(now);
        announcementRepository.save(template);
        if (due == null) return;

        Announcement occurrence = occurrenceOf(template, due, index + 1);
        claimAndDistribute(announcementRepository.save(occurrence));
        auditSystemAnnouncement(
                "GUI_LAP_THONG_BAO",
                "Hệ thống gửi lại thông báo định kỳ",
                findOrThrow(occurrence.getId()),
                beforeData);
    }

    /** Bản gửi lặp thứ {@code number} của thông báo gốc: cùng nội dung, đối tượng; hạn hiệu lực giữ cùng độ dài. */
    private Announcement occurrenceOf(Announcement template, Instant due, long number) {
        Announcement copy = new Announcement();
        copy.setCode(template.getCode() + "-" + number);
        copy.setTitle(template.getTitle());
        copy.setContent(template.getContent());
        copy.setType(template.getType());
        copy.setKind(template.getKind());
        copy.setPriority(template.getPriority());
        NotificationAudience audience = new NotificationAudience();
        audience.setType(template.getAudience().getType());
        audience.setTargetIds(List.copyOf(template.getAudience().getTargetIds()));
        copy.setAudience(audience);
        copy.setRequiresAcknowledgement(template.isRequiresAcknowledgement());
        copy.setAttachments(new ArrayList<>(template.getAttachments()));
        copy.setTargetPath(template.getTargetPath());
        copy.setScheduledAt(due);
        if (template.getExpiresAt() != null && template.getRecurrenceAnchorAt() != null) {
            Duration lifetime = Duration.between(template.getRecurrenceAnchorAt(), template.getExpiresAt());
            if (!lifetime.isNegative() && !lifetime.isZero()) copy.setExpiresAt(due.plus(lifetime));
        }
        copy.setRecurrence(AnnouncementRecurrence.NONE);
        copy.setRecurrenceParentId(template.getId());
        copy.setStatus(AnnouncementStatus.SCHEDULED);
        copy.setCreatedById(template.getCreatedById());
        copy.setCreatedByName(template.getCreatedByName());
        copy.setCreatedByRole(template.getCreatedByRole());
        Instant now = Instant.now();
        copy.setCreatedAt(now);
        copy.setUpdatedAt(now);
        return copy;
    }

    /** Thông báo gốc có lặp lại (bản gửi lặp thì không). */
    private boolean isRecurring(Announcement announcement) {
        return announcement.getRecurrence() != null
                && announcement.getRecurrence() != AnnouncementRecurrence.NONE
                && announcement.getRecurrenceParentId() == null;
    }

    /** Kế hoạch lặp của thông báo gốc. */
    private AnnouncementRecurrencePlan planOf(Announcement announcement) {
        return new AnnouncementRecurrencePlan(
                announcement.getRecurrence(), announcement.getRecurrenceAnchorAt(), announcement.getRecurrenceEndsAt());
    }

    /** Ngày dừng lặp phải ở tương lai và sau giờ gửi đầu; không lặp thì không được đặt ngày dừng. */
    private void validateRecurrence(AnnouncementRequest request) {
        AnnouncementRecurrence recurrence = request.recurrence();
        if (recurrence == null || recurrence == AnnouncementRecurrence.NONE) {
            if (request.recurrenceEndsAt() != null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Chỉ đặt ngày dừng khi thông báo có lặp lại");
            }
            return;
        }
        Instant first = request.scheduledAt() != null ? request.scheduledAt() : Instant.now();
        if (request.recurrenceEndsAt() != null && !request.recurrenceEndsAt().isAfter(first)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ngày dừng lặp phải sau lần gửi đầu tiên");
        }
    }

    /** Ghi nhật ký thao tác thông báo của người dùng. */
    private void auditAnnouncement(
            String action,
            String description,
            Announcement announcement,
            Object beforeData,
            User actor) {
        auditLogService.recordSuccess(
                AuditLogService.NOTIFICATION_CATEGORY,
                action,
                description,
                "ANNOUNCEMENT",
                announcement.getId(),
                announcement.getTitle(),
                beforeData,
                announcementState(announcement),
                actor,
                Map.of(
                        "code", announcement.getCode(),
                        "recipientCount", announcement.getRecipientCount(),
                        "requiresAcknowledgement", announcement.isRequiresAcknowledgement()));
    }

    /** Ghi nhật ký thao tác thông báo do hệ thống thực hiện. */
    private void auditSystemAnnouncement(
            String action,
            String description,
            Announcement announcement,
            Object beforeData) {
        auditLogService.recordSystemSuccess(
                AuditLogService.NOTIFICATION_CATEGORY,
                action,
                description,
                "ANNOUNCEMENT",
                announcement.getId(),
                announcement.getTitle(),
                beforeData,
                announcementState(announcement),
                Map.of(
                        "code", announcement.getCode(),
                        "recipientCount", announcement.getRecipientCount(),
                        "requiresAcknowledgement", announcement.isRequiresAcknowledgement()));
    }

    /** Trạng thái thông báo để ghi vào nhật ký (trước/sau). */
    private Map<String, Object> announcementState(Announcement announcement) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("status", announcement.getStatus().name());
        state.put("title", announcement.getTitle());
        state.put("type", announcement.getType());
        state.put("kind", announcement.getKind().name());
        state.put("priority", announcement.getPriority().name());
        state.put("audienceType", announcement.getAudience().getType().name());
        state.put("scheduledAt", announcement.getScheduledAt());
        state.put("publishedAt", announcement.getPublishedAt());
        state.put("expiresAt", announcement.getExpiresAt());
        state.put("recipientCount", announcement.getRecipientCount());
        state.put("recurrence", announcement.getRecurrence() == null ? "NONE" : announcement.getRecurrence().name());
        state.put("nextRunAt", announcement.getNextRunAt());
        return state;
    }

    /** Gán dữ liệu gửi lên vào thông báo (cắt khoảng trắng, chuẩn hóa đối tượng nhận). */
    private void applyRequest(Announcement announcement, AnnouncementRequest request) {
        announcement.setTitle(request.title().trim());
        announcement.setContent(request.content().trim());
        announcement.setType(request.type().trim().toUpperCase(Locale.ROOT));
        announcement.setKind(request.kind() == null ? NotifyKind.INFO : request.kind());
        announcement.setPriority(
                request.priority() == null ? NotificationPriority.NORMAL : request.priority());
        NotificationAudience audience = new NotificationAudience();
        audience.setType(request.audience().type());
        audience.setTargetIds(normalizeIds(request.audience().targetIds()));
        announcement.setAudience(audience);
        announcement.setRequiresAcknowledgement(request.requiresAcknowledgement());
        announcement.setAttachments(toAttachments(request.attachments()));
        announcement.setTargetPath(normalize(request.targetPath()));
        announcement.setScheduledAt(request.scheduledAt());
        announcement.setExpiresAt(request.expiresAt());
        AnnouncementRecurrence recurrence =
                request.recurrence() == null ? AnnouncementRecurrence.NONE : request.recurrence();
        announcement.setRecurrence(recurrence);
        announcement.setRecurrenceEndsAt(recurrence == AnnouncementRecurrence.NONE ? null : request.recurrenceEndsAt());
        announcement.setUpdatedAt(Instant.now());
    }

    /** Tệp đính kèm của thông báo. */
    private List<NotificationAttachment> toAttachments(List<AttachmentRequest> values) {
        if (values == null) {
            return List.of();
        }
        List<NotificationAttachment> result = new ArrayList<>();
        for (AttachmentRequest value : values) {
            NotificationAttachment attachment = new NotificationAttachment();
            attachment.setName(value.name().trim());
            attachment.setUrl(value.url().trim());
            attachment.setContentType(normalize(value.contentType()));
            attachment.setSize(value.size());
            result.add(attachment);
        }
        return result;
    }

    /** Danh sách id đã cắt khoảng trắng, bỏ rỗng và trùng. */
    private List<String> normalizeIds(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream().filter(value -> value != null && !value.isBlank())
                .map(String::trim).distinct().toList();
    }

    /** Thời gian hết hiệu lực phải sau thời gian phát hành. */
    private void validateTimes(Instant scheduledAt, Instant expiresAt) {
        if (expiresAt != null && scheduledAt != null && !expiresAt.isAfter(scheduledAt)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thời gian hết hiệu lực phải sau thời gian phát hành");
        }
        if (expiresAt != null && !expiresAt.isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thời gian hết hiệu lực phải ở tương lai");
        }
    }

    /** Người dùng hiện tại phải là quản trị viên hoặc nhân viên. */
    private User requireManager() {
        User user = currentUserService.requireCurrentUser();
        if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.EMPLOYEE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Chỉ admin hoặc nhân viên được quản lý thông báo");
        }
        return user;
    }

    /** Thông báo theo id; không thấy thì 404. */
    private Announcement findOrThrow(String id) {
        return announcementRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy thông báo"));
    }

    /** Chuỗi đã cắt khoảng trắng; rỗng thì null. */
    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** Trang ≥ 0 và kích thước 1–100. */
    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải từ 1 đến 100");
        }
    }
}
