package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.notification.Notify;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifySourceType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface NotifyRepository extends MongoRepository<Notify, String> {
    Page<Notify> findByRecipientId(String recipientId, Pageable pageable);

    Optional<Notify> findByIdAndRecipientId(String id, String recipientId);

    long countByRecipientIdAndReadAtIsNull(String recipientId);

    Page<Notify> findBySourceTypeAndSourceId(
            NotifySourceType sourceType, String sourceId, Pageable pageable);

    long countBySourceTypeAndSourceId(NotifySourceType sourceType, String sourceId);

    boolean existsBySourceTypeAndSourceIdAndRecipientId(
            NotifySourceType sourceType, String sourceId, String recipientId);

    long countBySourceTypeAndSourceIdAndReadAtIsNotNull(NotifySourceType sourceType, String sourceId);

    long countBySourceTypeAndSourceIdAndAcknowledgedAtIsNotNull(
            NotifySourceType sourceType, String sourceId);
}
