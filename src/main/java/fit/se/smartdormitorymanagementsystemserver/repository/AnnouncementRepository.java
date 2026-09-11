package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.AnnouncementStatus;
import fit.se.smartdormitorymanagementsystemserver.models.notification.Announcement;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface AnnouncementRepository extends MongoRepository<Announcement, String> {
    Page<Announcement> findByStatus(AnnouncementStatus status, Pageable pageable);

    List<Announcement> findByStatusAndScheduledAtLessThanEqual(
            AnnouncementStatus status, Instant scheduledAt);

    List<Announcement> findByStatusAndExpiresAtLessThanEqual(
            AnnouncementStatus status, Instant expiresAt);

    List<Announcement> findByStatus(AnnouncementStatus status);
}
