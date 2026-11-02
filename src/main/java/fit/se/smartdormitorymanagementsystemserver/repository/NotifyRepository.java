package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.NotifySourceType;
import fit.se.smartdormitorymanagementsystemserver.models.notification.Notify;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

/** Truy cập dữ liệu thông báo gửi tới một người (MongoDB). */
public interface NotifyRepository extends MongoRepository<Notify, String> {
    /** Các bản ghi theo recipientId. */
    Page<Notify> findByRecipientId(String recipientId, Pageable pageable);

    /** Bản ghi theo id và recipientId. */
    Optional<Notify> findByIdAndRecipientId(String id, String recipientId);

    /** Đếm bản ghi theo recipientId và readAt là null. */
    long countByRecipientIdAndReadAtIsNull(String recipientId);

    /** Các bản ghi theo sourceType và sourceId. */
    Page<Notify> findBySourceTypeAndSourceId(
            NotifySourceType sourceType, String sourceId, Pageable pageable);

    /** Đếm bản ghi theo sourceType và sourceId. */
    long countBySourceTypeAndSourceId(NotifySourceType sourceType, String sourceId);

    /** Có bản ghi nào theo sourceType và sourceId và recipientId. */
    boolean existsBySourceTypeAndSourceIdAndRecipientId(
            NotifySourceType sourceType, String sourceId, String recipientId);

    /** Đếm bản ghi theo sourceType và sourceId và readAt khác null. */
    long countBySourceTypeAndSourceIdAndReadAtIsNotNull(NotifySourceType sourceType, String sourceId);

    /** Đếm bản ghi theo sourceType và sourceId và acknowledgedAt khác null. */
    long countBySourceTypeAndSourceIdAndAcknowledgedAtIsNotNull(
            NotifySourceType sourceType, String sourceId);
}
