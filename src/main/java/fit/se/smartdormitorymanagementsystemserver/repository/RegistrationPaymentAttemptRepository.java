package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.PaymentAttemptStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationPaymentAttempt;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu lượt thanh toán lệ phí đăng ký (PostgreSQL). */
public interface RegistrationPaymentAttemptRepository extends JpaRepository<RegistrationPaymentAttempt, String> {
    /** Bản ghi theo paymentCode. */
    Optional<RegistrationPaymentAttempt> findByPaymentCode(String code);
    /** Bản ghi đầu tiên theo registration.id, sắp theo createdAt giảm dần. */
    Optional<RegistrationPaymentAttempt> findFirstByRegistration_IdOrderByCreatedAtDesc(String id);
    /** Bản ghi đầu tiên theo registration.id và status, sắp theo createdAt giảm dần. */
    Optional<RegistrationPaymentAttempt> findFirstByRegistration_IdAndStatusOrderByCreatedAtDesc(
            String id, PaymentAttemptStatus status);
    /** Các bản ghi theo registration.id và status. */
    List<RegistrationPaymentAttempt> findByRegistration_IdAndStatus(String id, PaymentAttemptStatus status);
    /** Có bản ghi nào theo paymentCode. */
    boolean existsByPaymentCode(String code);
    /** Các bản ghi theo status. */
    List<RegistrationPaymentAttempt> findByStatus(PaymentAttemptStatus status);
}
