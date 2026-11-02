package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.SepayTransactionStatus;
import fit.se.smartdormitorymanagementsystemserver.models.SepayTransaction;
import java.time.OffsetDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu giao dịch chuyển khoản SePay (PostgreSQL). */
public interface SepayTransactionRepository
        extends JpaRepository<SepayTransaction, Long>, JpaSpecificationExecutor<SepayTransaction> {
    /** Các bản ghi theo processingStatus. */
    Page<SepayTransaction> findByProcessingStatus(SepayTransactionStatus status, Pageable pageable);

    /** Giao dịch thuộc hệ thống là giao dịch đã khớp được với một lần tạo QR thanh toán. */
    long countByAttemptIdIsNotNull();

    /** Đếm bản ghi theo attemptId khác null và processingStatus. */
    long countByAttemptIdIsNotNullAndProcessingStatus(SepayTransactionStatus status);

    @Modifying
    @Query(value = "INSERT INTO sepay_transactions (id, raw_payload, processing_status, received_at) "
            + "VALUES (:id, :payload, 'REVIEW_REQUIRED', :receivedAt) ON CONFLICT (id) DO NOTHING",
            nativeQuery = true)
    /**
     * Lưu giao dịch SePay mới ở trạng thái cần xem xét; đã có cùng id thì bỏ qua (chống webhook gửi lặp). Trả số dòng đã thêm.
     */
    int insertIfAbsent(@Param("id") long id, @Param("payload") String payload,
            @Param("receivedAt") OffsetDateTime receivedAt);
}
