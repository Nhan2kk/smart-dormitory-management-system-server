package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AnnouncementRecipientResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AudienceRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifySourceType;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.notification.Announcement;
import fit.se.smartdormitorymanagementsystemserver.models.notification.Notify;
import fit.se.smartdormitorymanagementsystemserver.repository.AnnouncementRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.NotifyRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Danh sách người nhận của một thông báo chung, kèm mã và họ tên.
 *
 * <p>Đã gửi: lấy từ các bản thông báo đã phát (kèm đã đọc / đã xác nhận). Chưa gửi (nháp, đang hẹn
 * giờ, đã hủy): tính theo phạm vi đã chọn, giống lúc phát hành.
 */
@Service
public class AnnouncementRecipientDirectory {
    private final AnnouncementRepository announcementRepository;
    private final NotifyRepository notifyRepository;
    private final UserRepository userRepository;
    private final NotificationAudienceResolver audienceResolver;

    /** Tạo danh bạ người nhận thông báo. */
    public AnnouncementRecipientDirectory(
            AnnouncementRepository announcementRepository,
            NotifyRepository notifyRepository,
            UserRepository userRepository,
            NotificationAudienceResolver audienceResolver) {
        this.announcementRepository = announcementRepository;
        this.notifyRepository = notifyRepository;
        this.userRepository = userRepository;
        this.audienceResolver = audienceResolver;
    }

    /** Người nhận của thông báo: đã gửi thì lấy từ lịch sử gửi, chưa gửi thì tính theo đối tượng nhận. */
    @Transactional(readOnly = true)
    public PageResponse<AnnouncementRecipientResponse> getRecipients(String announcementId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải từ 1 đến 100");
        }
        Announcement announcement = announcementRepository.findById(announcementId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy thông báo"));
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "createdAt"));
        Page<Notify> deliveries = notifyRepository.findBySourceTypeAndSourceId(
                NotifySourceType.ANNOUNCEMENT, announcementId, pageable);
        if (deliveries.getTotalElements() > 0) {
            return PageResponse.from(delivered(deliveries));
        }
        return PageResponse.from(planned(announcement, PageRequest.of(page, size)));
    }

    /** Người nhận đã được gửi kèm trạng thái đọc. */
    private Page<AnnouncementRecipientResponse> delivered(Page<Notify> deliveries) {
        Map<String, User> users = userRepository
                .findAllById(deliveries.getContent().stream().map(Notify::getRecipientId).toList())
                .stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return deliveries.map(notify -> {
            User user = users.get(notify.getRecipientId());
            return new AnnouncementRecipientResponse(
                    notify.getRecipientId(),
                    user != null ? code(user) : notify.getRecipientUsername(),
                    user != null ? user.getFullName() : null,
                    user != null ? user.getRole().name() : null,
                    true,
                    notify.getReadAt(),
                    notify.getAcknowledgedAt());
        });
    }

    /** Người nhận dự kiến theo đối tượng của thông báo chưa phát hành. */
    private Page<AnnouncementRecipientResponse> planned(Announcement announcement, PageRequest pageable) {
        AudienceRequest audience = new AudienceRequest(
                announcement.getAudience().getType(), announcement.getAudience().getTargetIds());
        List<User> recipients = audienceResolver.resolveCandidates(audience).stream()
                .sorted(Comparator.comparing(User::getFullName, Comparator.nullsLast(String::compareTo)))
                .toList();
        int from = Math.min((int) pageable.getOffset(), recipients.size());
        int to = Math.min(from + pageable.getPageSize(), recipients.size());
        List<AnnouncementRecipientResponse> content = recipients.subList(from, to).stream()
                .map(user -> new AnnouncementRecipientResponse(
                        user.getId(), code(user), user.getFullName(), user.getRole().name(), false, null, null))
                .toList();
        return new PageImpl<>(content, pageable, recipients.size());
    }

    /** Mã sinh viên hoặc tên đăng nhập. */
    private static String code(User user) {
        if (user instanceof Student student && student.getStudentCode() != null) {
            return student.getStudentCode();
        }
        return user.getUsername();
    }
}
