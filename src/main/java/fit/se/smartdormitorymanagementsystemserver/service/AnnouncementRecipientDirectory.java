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
import java.text.Collator;
import java.util.Comparator;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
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
    /** So chuỗi theo thứ tự tiếng Việt, giá trị rỗng xếp cuối. */
    private static final Comparator<String> NULLS_LAST_TEXT =
            Comparator.nullsLast(Collator.getInstance(Locale.forLanguageTag("vi-VN"))::compare);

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

    /**
     * Người nhận của thông báo: đã gửi thì lấy từ lịch sử gửi, chưa gửi thì tính theo đối tượng nhận.
     * Sắp xếp theo cột bảng (mã, họ tên, vai trò, trạng thái, thời điểm đọc) khi có {@code sortBy}.
     */
    @Transactional(readOnly = true)
    public PageResponse<AnnouncementRecipientResponse> getRecipients(
            String announcementId, int page, int size, String sortBy, String sortDirection) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải từ 1 đến 100");
        }
        Announcement announcement = announcementRepository.findById(announcementId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy thông báo"));
        if (sortBy != null && !sortBy.isBlank()) {
            return sortedRecipients(announcement, page, size, recipientOrder(sortBy, sortDirection));
        }
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "createdAt"));
        Page<Notify> deliveries = notifyRepository.findBySourceTypeAndSourceId(
                NotifySourceType.ANNOUNCEMENT, announcementId, pageable);
        if (deliveries.getTotalElements() > 0) {
            return PageResponse.from(delivered(deliveries));
        }
        return PageResponse.from(planned(announcement, PageRequest.of(page, size)));
    }

    /**
     * Toàn bộ người nhận (đã gửi hoặc dự kiến) sắp theo cột rồi cắt trang. Thông tin họ tên, vai trò
     * nằm ở bảng người dùng còn lịch sử gửi ở kho thông báo, nên phải ghép trước khi sắp xếp.
     */
    private PageResponse<AnnouncementRecipientResponse> sortedRecipients(
            Announcement announcement, int page, int size, Comparator<AnnouncementRecipientResponse> order) {
        Page<Notify> deliveries = notifyRepository.findBySourceTypeAndSourceId(
                NotifySourceType.ANNOUNCEMENT, announcement.getId(), Pageable.unpaged());
        List<AnnouncementRecipientResponse> all = deliveries.getTotalElements() > 0
                ? delivered(deliveries).getContent()
                : planned(announcement, PageRequest.of(0, Integer.MAX_VALUE)).getContent();
        List<AnnouncementRecipientResponse> sorted = all.stream().sorted(order).toList();
        int from = Math.min(page * size, sorted.size());
        int to = Math.min(from + size, sorted.size());
        return PageResponse.from(new PageImpl<>(sorted.subList(from, to), PageRequest.of(page, size), sorted.size()));
    }

    /** Thứ tự theo khóa cột của bảng người nhận; khóa lạ hoặc chiều lạ trả lỗi 400. */
    private static Comparator<AnnouncementRecipientResponse> recipientOrder(String sortBy, String sortDirection) {
        Comparator<AnnouncementRecipientResponse> order = switch (sortBy) {
            case "code" -> Comparator.comparing(AnnouncementRecipientResponse::code, NULLS_LAST_TEXT);
            case "name" -> Comparator.comparing(AnnouncementRecipientResponse::fullName, NULLS_LAST_TEXT);
            case "role" -> Comparator.comparing(AnnouncementRecipientResponse::role, NULLS_LAST_TEXT);
            case "status" -> Comparator.comparingInt(AnnouncementRecipientDirectory::statusRank);
            case "readAt" -> Comparator.comparing(
                    AnnouncementRecipientResponse::readAt, Comparator.nullsLast(Comparator.naturalOrder()));
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "Cột sắp xếp không hợp lệ");
        };
        Sort.Direction direction;
        try {
            direction = Sort.Direction.fromString(sortDirection == null ? "asc" : sortDirection);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Chiều sắp xếp không hợp lệ");
        }
        order = direction.isDescending() ? order.reversed() : order;
        return order.thenComparing(AnnouncementRecipientResponse::userId, NULLS_LAST_TEXT);
    }

    /** Thứ tự trạng thái: chưa gửi, chưa đọc, đã đọc, đã xác nhận. */
    private static int statusRank(AnnouncementRecipientResponse recipient) {
        if (!recipient.delivered()) return 0;
        if (recipient.acknowledgedAt() != null) return 3;
        return recipient.readAt() != null ? 2 : 1;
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
