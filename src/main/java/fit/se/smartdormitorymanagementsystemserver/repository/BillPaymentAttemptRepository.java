package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.PaymentAttemptStatus;
import fit.se.smartdormitorymanagementsystemserver.models.BillPaymentAttempt;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu lượt thanh toán QR của hóa đơn (PostgreSQL). */
public interface BillPaymentAttemptRepository extends JpaRepository<BillPaymentAttempt, String> {
    /** Bản ghi theo paymentCode. */
    Optional<BillPaymentAttempt> findByPaymentCode(String code);
    /** Bản ghi đầu tiên theo bill.id, sắp theo createdAt giảm dần. */
    Optional<BillPaymentAttempt> findFirstByBill_IdOrderByCreatedAtDesc(String billId);
    /** Các bản ghi theo bill.id và status. */
    List<BillPaymentAttempt> findByBill_IdAndStatus(String billId, PaymentAttemptStatus status);
    /** Các bản ghi theo status. */
    List<BillPaymentAttempt> findByStatus(PaymentAttemptStatus status);
    /** Có bản ghi nào theo paymentCode. */
    boolean existsByPaymentCode(String code);
}
