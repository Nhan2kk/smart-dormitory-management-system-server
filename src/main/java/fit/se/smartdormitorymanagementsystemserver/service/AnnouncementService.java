package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AnnouncementRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AnnouncementDeliveryStatsResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AnnouncementResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AttachmentRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AudienceRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotifyDeliveryResponse;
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
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class AnnouncementService {
    private static final Logger LOGGER = LoggerFactory.getLogger(AnnouncementService.class);
    private static final DateTimeFormatter CODE_DATE =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final AnnouncementRepository announcementRepository;
    private final NotificationAudienceResolver audienceResolver;
    private final NotifyService notifyService;
    private final NotifyRepository notifyRepository;
    private final CurrentUserService currentUserService;

    public AnnouncementService(
            AnnouncementRepository announcementRepository,
            NotificationAudienceResolver audienceResolver,
            NotifyService notifyService,
            NotifyRepository notifyRepository,
            CurrentUserService currentUserService) {
        this.announcementRepository = announcementRepository;
        this.audienceResolver = audienceResolver;
        this.notifyService = notifyService;
        this.notifyRepository = notifyRepository;
        this.currentUserService = currentUserService;
    }

    public AnnouncementResponse create(AnnouncementRequest request) {
        User creator = requireManager();
        validateTimes(request.scheduledAt(), request.expiresAt());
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
        return AnnouncementResponse.from(announcementRepository.save(announcement));
    }

    public AnnouncementResponse update(String id, AnnouncementRequest request) {
        requireManager();
        validateTimes(request.scheduledAt(), request.expiresAt());
        Announcement announcement = findOrThrow(id);
        if (announcement.getStatus() != AnnouncementStatus.DRAFT
                && announcement.getStatus() != AnnouncementStatus.SCHEDULED) {
            throw new ApiException(HttpStatus.CONFLICT, "Chỉ được sửa thông báo nháp hoặc đang lên lịch");
        }
        applyRequest(announcement, request);
        if (announcement.getStatus() == AnnouncementStatus.SCHEDULED && request.scheduledAt() == null) {
            announcement.setStatus(AnnouncementStatus.DRAFT);
        }
        return AnnouncementResponse.from(announcementRepository.save(announcement));
    }

    public AnnouncementResponse publish(String id) {
        requireManager();
        Announcement announcement = findOrThrow(id);
        if (announcement.getStatus() != AnnouncementStatus.DRAFT
                && announcement.getStatus() != AnnouncementStatus.SCHEDULED) {
            throw new ApiException(HttpStatus.CONFLICT, "Thông báo không còn ở trạng thái có thể phát hành");
        }
        Instant now = Instant.now();
        if (announcement.getScheduledAt() != null && announcement.getScheduledAt().isAfter(now)) {
            announcement.setStatus(AnnouncementStatus.SCHEDULED);
            announcement.setUpdatedAt(now);
            return AnnouncementResponse.from(announcementRepository.save(announcement));
        }
        claimAndDistribute(announcement);
        return AnnouncementResponse.from(findOrThrow(id));
    }

    public AnnouncementResponse cancel(String id) {
        requireManager();
        Announcement announcement = findOrThrow(id);
        if (announcement.getStatus() != AnnouncementStatus.DRAFT
                && announcement.getStatus() != AnnouncementStatus.SCHEDULED) {
            throw new ApiException(HttpStatus.CONFLICT, "Chỉ được hủy thông báo nháp hoặc đang lên lịch");
        }
        announcement.setStatus(AnnouncementStatus.CANCELLED);
        announcement.setUpdatedAt(Instant.now());
        return AnnouncementResponse.from(announcementRepository.save(announcement));
    }

    public AnnouncementResponse getById(String id) {
        requireManager();
        return AnnouncementResponse.from(findOrThrow(id));
    }

    public PageResponse<AnnouncementResponse> getAll(int page, int size, String statusValue) {
        requireManager();
        validatePage(page, size);
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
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

    public PageResponse<NotifyDeliveryResponse> getDeliveries(String id, int page, int size) {
        requireManager();
        findOrThrow(id);
        validatePage(page, size);
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(notifyRepository
                .findBySourceTypeAndSourceId(NotifySourceType.ANNOUNCEMENT, id, pageable)
                .map(NotifyDeliveryResponse::from));
    }

    @Scheduled(fixedDelayString = "${app.notification.scheduler-delay-ms:30000}")
    public void processSchedules() {
        Instant now = Instant.now();
        for (Announcement announcement : announcementRepository.findByStatusAndScheduledAtLessThanEqual(
                AnnouncementStatus.SCHEDULED, now)) {
            try {
                claimAndDistribute(announcement);
            } catch (OptimisticLockingFailureException exception) {
                LOGGER.debug("Announcement {} is being published by another instance", announcement.getId());
            } catch (Exception exception) {
                LOGGER.error("Cannot publish scheduled announcement {}", announcement.getId(), exception);
            }
        }
        for (Announcement announcement : announcementRepository.findByStatus(AnnouncementStatus.PUBLISHING)) {
            try {
                distributeClaimed(
                        announcement,
                        audienceResolver.resolveSnapshot(announcement.getResolvedRecipientIds()));
            } catch (Exception exception) {
                LOGGER.error("Cannot recover publishing announcement {}", announcement.getId(), exception);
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
        announcement.setUpdatedAt(now);
        announcementRepository.save(announcement);
    }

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
        announcement.setUpdatedAt(Instant.now());
    }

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

    private List<String> normalizeIds(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream().filter(value -> value != null && !value.isBlank())
                .map(String::trim).distinct().toList();
    }

    private void validateTimes(Instant scheduledAt, Instant expiresAt) {
        if (expiresAt != null && scheduledAt != null && !expiresAt.isAfter(scheduledAt)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thời gian hết hiệu lực phải sau thời gian phát hành");
        }
        if (expiresAt != null && !expiresAt.isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thời gian hết hiệu lực phải ở tương lai");
        }
    }

    private User requireManager() {
        User user = currentUserService.requireCurrentUser();
        if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.EMPLOYEE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Chỉ admin hoặc nhân viên được quản lý thông báo");
        }
        return user;
    }

    private Announcement findOrThrow(String id) {
        return announcementRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy thông báo"));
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
