package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityPaymentAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomUtilityPaymentAttemptRepository
    extends JpaRepository<RoomUtilityPaymentAttempt, String> {
  java.util.Optional<RoomUtilityPaymentAttempt> findByPaymentCode(String code);

  boolean existsByPaymentCode(String code);

  java.util.List<RoomUtilityPaymentAttempt> findByBill_IdOrderByCreatedAtDesc(String billId);
}
