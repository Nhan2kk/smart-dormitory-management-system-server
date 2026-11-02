package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceFeedback;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu đánh giá sau sửa chữa (PostgreSQL). */
public interface SupportMaintenanceFeedbackRepository extends JpaRepository<SupportMaintenanceFeedback, String> {
    /** Các bản ghi theo request.id, sắp theo occurredAt tăng dần. */
    List<SupportMaintenanceFeedback> findByRequest_IdOrderByOccurredAtAsc(String requestId);
}
