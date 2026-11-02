package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityPaymentAttempt;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu lượt thanh toán hóa đơn điện nước (PostgreSQL). */
public interface RoomUtilityPaymentAttemptRepository
    extends JpaRepository<RoomUtilityPaymentAttempt, String> {
  /** Bản ghi theo paymentCode. */
  Optional<RoomUtilityPaymentAttempt> findByPaymentCode(String code);

  /** Có bản ghi nào theo paymentCode. */
  boolean existsByPaymentCode(String code);

  /** Các bản ghi theo bill.id, sắp theo createdAt giảm dần. */
  List<RoomUtilityPaymentAttempt> findByBill_IdOrderByCreatedAtDesc(String billId);
}
