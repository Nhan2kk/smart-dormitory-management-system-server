package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.RefundSource;
import fit.se.smartdormitorymanagementsystemserver.models.RefundLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RefundLogRepository extends JpaRepository<RefundLog, String> {
  List<RefundLog> findAllByOrderByRefundedAtDesc();

  /** Một yêu cầu chỉ có một dòng nhật ký hoàn tiền. */
  java.util.Optional<RefundLog> findBySourceAndRequestId(RefundSource source, String requestId);

  boolean existsByRefundCode(String refundCode);
}
