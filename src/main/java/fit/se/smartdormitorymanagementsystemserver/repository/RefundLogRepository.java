package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.RefundSource;
import fit.se.smartdormitorymanagementsystemserver.models.RefundLog;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu nhật ký hoàn tiền (PostgreSQL). */
public interface RefundLogRepository extends JpaRepository<RefundLog, String> {
  /** Các bản ghi theo , sắp theo refundedAt giảm dần. */
  List<RefundLog> findAllByOrderByRefundedAtDesc();

  /** Một yêu cầu chỉ có một dòng nhật ký hoàn tiền. */
  Optional<RefundLog> findBySourceAndRequestId(RefundSource source, String requestId);

  /** Có bản ghi nào theo refundCode. */
  boolean existsByRefundCode(String refundCode);
}
