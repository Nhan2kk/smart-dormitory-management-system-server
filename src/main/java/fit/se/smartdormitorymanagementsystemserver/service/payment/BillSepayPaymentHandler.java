package fit.se.smartdormitorymanagementsystemserver.service.payment;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.BillPaymentEvent;
import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentAttemptStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.SepayReviewReason;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import fit.se.smartdormitorymanagementsystemserver.models.BillPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.repository.BillPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BillRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Xử lý tiền SePay trả cho hoá đơn phát sinh (webhook gọi khi mã thanh toán thuộc một hoá đơn). */
@Component
public class BillSepayPaymentHandler {
    private final EntityReferenceResolver references;
    private final BillPaymentAttemptRepository attempts;
    private final BillRepository bills;
    private final BillPaymentCompletion completion;
    private final RegistrationPaymentPublisher publisher;

    /** Tạo bộ xử lý giao dịch SePay cho hóa đơn. */
    public BillSepayPaymentHandler(EntityReferenceResolver references, BillPaymentAttemptRepository attempts, BillRepository bills,
            BillPaymentCompletion completion, RegistrationPaymentPublisher publisher) {
        this.references = references;
        this.attempts = attempts;
        this.bills = bills;
        this.completion = completion;
        this.publisher = publisher;
    }

    /** Lượt thanh toán hóa đơn theo mã thanh toán trong nội dung chuyển khoản. */
    public Optional<BillPaymentAttempt> findAttempt(String paymentCode) {
        return attempts.findByPaymentCode(paymentCode);
    }

    /**
     * Ghi nhận tiền cho hoá đơn. Trả về lý do cần đối soát, hoặc null khi đã xác nhận thanh toán.
     * Tiền đến bằng QR đã hết 15 phút vẫn nhận nếu hoá đơn còn nợ đúng số tiền đó.
     */
    public SepayReviewReason settle(BillPaymentAttempt attempt, long transferAmount, long sepayTransactionId) {
        Bill bill = bills.findLockedById(attempt.getBill().getId()).orElse(null);
        if (bill == null || bill.getStatus() == BillStatus.CANCELLED) return SepayReviewReason.BILL_NOT_PAYABLE;
        if (bill.getStatus() == BillStatus.PAID) return SepayReviewReason.ALREADY_PAID;
        if (transferAmount != attempt.getAmountVnd() || bill.getAmount().longValue() != attempt.getAmountVnd()) {
            return SepayReviewReason.AMOUNT_MISMATCH;
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        attempt.setStatus(PaymentAttemptStatus.PAID);
        attempt.setPaidAt(now);
        attempt.setSepayTransaction(references.sepayTransaction(sepayTransactionId));
        attempts.save(attempt);
        for (BillPaymentAttempt other : attempts.findByBill_IdAndStatus(bill.getId(), PaymentAttemptStatus.PENDING)) {
            if (!other.getId().equals(attempt.getId())) {
                other.setStatus(PaymentAttemptStatus.EXPIRED);
                attempts.save(other);
            }
        }
        Bill saved = completion.completeBySepay(bill, attempt.getPaymentCode(), sepayTransactionId, now);
        publisher.publishBill(saved.studentId(), new BillPaymentEvent(saved.getId(), attempt.getId(), "PAID",
                saved.getStatus().name(), now, attempt.getAmountVnd()));
        return null;
    }
}
