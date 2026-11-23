package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.AnnouncementStatus;
import fit.se.smartdormitorymanagementsystemserver.models.notification.Announcement;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

/** Truy cập dữ liệu thông báo chung (MongoDB). */
public interface AnnouncementRepository extends MongoRepository<Announcement, String> {
    /** Các bản ghi theo status. */
    Page<Announcement> findByStatus(AnnouncementStatus status, Pageable pageable);

    /** Các bản ghi theo status và scheduledAt ≤ tham số. */
    List<Announcement> findByStatusAndScheduledAtLessThanEqual(
            AnnouncementStatus status, Instant scheduledAt);

    /** Các bản ghi theo status và expiresAt ≤ tham số. */
    List<Announcement> findByStatusAndExpiresAtLessThanEqual(
            AnnouncementStatus status, Instant expiresAt);

    /** Các bản ghi theo status. */
    List<Announcement> findByStatus(AnnouncementStatus status);

    /** Thông báo lặp lại tới lần gửi tiếp theo (nextRunAt ≤ tham số). */
    List<Announcement> findByNextRunAtLessThanEqual(Instant now);
}
