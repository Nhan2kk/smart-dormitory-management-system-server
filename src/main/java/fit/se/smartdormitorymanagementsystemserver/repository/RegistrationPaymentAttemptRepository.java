package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.PaymentAttemptStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationPaymentAttempt;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistrationPaymentAttemptRepository extends JpaRepository<RegistrationPaymentAttempt, String> {
    Optional<RegistrationPaymentAttempt> findByPaymentCode(String code);
    Optional<RegistrationPaymentAttempt> findFirstByRegistrationIdOrderByCreatedAtDesc(String id);
    Optional<RegistrationPaymentAttempt> findFirstByRegistrationIdAndStatusOrderByCreatedAtDesc(
            String id, PaymentAttemptStatus status);
    List<RegistrationPaymentAttempt> findByRegistrationIdAndStatus(String id, PaymentAttemptStatus status);
    boolean existsByPaymentCode(String code);
    List<RegistrationPaymentAttempt> findByStatus(PaymentAttemptStatus status);
}
