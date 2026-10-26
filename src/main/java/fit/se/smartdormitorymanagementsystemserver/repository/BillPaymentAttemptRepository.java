package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.PaymentAttemptStatus;
import fit.se.smartdormitorymanagementsystemserver.models.BillPaymentAttempt;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BillPaymentAttemptRepository extends JpaRepository<BillPaymentAttempt, String> {
    Optional<BillPaymentAttempt> findByPaymentCode(String code);
    Optional<BillPaymentAttempt> findFirstByBill_IdOrderByCreatedAtDesc(String billId);
    List<BillPaymentAttempt> findByBill_IdAndStatus(String billId, PaymentAttemptStatus status);
    List<BillPaymentAttempt> findByStatus(PaymentAttemptStatus status);
    boolean existsByPaymentCode(String code);
}
