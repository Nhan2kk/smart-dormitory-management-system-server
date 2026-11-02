package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.PasswordResetRequest;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu yêu cầu đặt lại mật khẩu (PostgreSQL). */
public interface PasswordResetRequestRepository extends JpaRepository<PasswordResetRequest, String> {
    /** Bản ghi đầu tiên theo user.id, sắp theo createdAt giảm dần. */
    Optional<PasswordResetRequest> findFirstByUser_IdOrderByCreatedAtDesc(String userId);

    /** Xóa các bản ghi theo expiresAt trước tham số. */
    long deleteByExpiresAtBefore(OffsetDateTime cutoff);
}
