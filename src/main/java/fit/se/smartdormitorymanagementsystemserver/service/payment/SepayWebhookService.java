package fit.se.smartdormitorymanagementsystemserver.service.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.RegistrationPaymentEvent;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.SepayWebhookPayload;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.BillPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.models.SepayTransaction;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.SepayTransactionRepository;
import fit.se.smartdormitorymanagementsystemserver.service.BusinessNotifier;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationService;
import fit.se.smartdormitorymanagementsystemserver.service.RoomUtilityService;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Xử lý giao dịch chuyển khoản SePay: khớp mã thanh toán với đơn đăng ký/hóa đơn, ghi nhận đã thanh toán. */
@Service
public class SepayWebhookService {
    private final EntityReferenceResolver references;
    private static final Logger log = LoggerFactory.getLogger(SepayWebhookService.class);
    private final SepayProperties properties;
    private final ObjectMapper mapper;
    private final SepayTransactionRepository transactions;
    private final RegistrationPaymentAttemptRepository attempts;
    private final RegistrationRepository registrations;
    private final RegistrationService registrationService;
    private final RegistrationPaymentPublisher publisher;
    private final BusinessNotifier notifier;
    private final EntityManager entityManager;
    private final BillSepayPaymentHandler billPayments;

    /** Tạo dịch vụ xử lý webhook SePay. */
    public SepayWebhookService(EntityReferenceResolver references, SepayProperties properties, ObjectMapper mapper, SepayTransactionRepository transactions,
            RegistrationPaymentAttemptRepository attempts, RegistrationRepository registrations,
            RegistrationService registrationService, RegistrationPaymentPublisher publisher, BusinessNotifier notifier,
            EntityManager entityManager, BillSepayPaymentHandler billPayments) {
        this.references = references;
        this.properties = properties;
        this.mapper = mapper;
        this.transactions = transactions;
        this.attempts = attempts;
        this.registrations = registrations;
        this.registrationService = registrationService;
        this.publisher = publisher;
        this.notifier = notifier;
        this.entityManager = entityManager;
        this.billPayments = billPayments;
    }

    @Autowired
    private RoomUtilityPaymentAttemptRepository roomAttempts;
    @Autowired
    private RoomUtilityService roomUtilities;

    /**
     * Lưu giao dịch (bỏ qua giao dịch trùng), tìm mã thanh toán và khớp với khoản cần thu;
     * sai số tiền/không thấy mã thì chuyển sang cần BQL xem xét.
     */
    @Transactional
    public void handle(byte[] rawBody) {
        SepayWebhookPayload payload;
        try { payload = mapper.readValue(rawBody, SepayWebhookPayload.class); }
        catch (Exception error) { throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid SePay payload"); }
        if (payload.id() == null || payload.id() < 1 || payload.transferAmount() == null)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Missing SePay transaction fields");
        if (transactions.existsById(payload.id())) return;
        // Chỉ lưu giao dịch thuộc hệ thống: tiền vào đúng tài khoản KTX và nội dung chứa mã thanh toán
        // do hệ thống sinh (đăng ký KTX hoặc hoá đơn). Giao dịch khác bỏ qua, không lưu.
        String code = systemCode(payload);
        RegistrationPaymentAttempt attempt = code == null ? null : attempts.findByPaymentCode(code).orElse(null);
        BillPaymentAttempt billAttempt = code == null || attempt != null ? null
                : billPayments.findAttempt(code).orElse(null);
        var roomAttempt = code == null || attempt != null || billAttempt != null || roomAttempts == null ? null : roomAttempts.findByPaymentCode(code).orElse(null);
        if (attempt == null && billAttempt == null && roomAttempt == null) {
            log.info("Skipped SePay transaction {} outside system scope", payload.id());
            return;
        }
        String raw = new String(rawBody, StandardCharsets.UTF_8);
        if (transactions.insertIfAbsent(payload.id(), raw, OffsetDateTime.now(ZoneOffset.UTC)) == 0) return;
        SepayTransaction tx = entityManager.find(SepayTransaction.class, payload.id());
        tx.setId(payload.id());
        tx.setGateway(payload.gateway());
        tx.setAccountNumber(payload.accountNumber());
        tx.setSubAccount(payload.subAccount());
        tx.setCode(code);
        tx.setContent(payload.content());
        tx.setReferenceCode(payload.referenceCode());
        tx.setDescription(payload.description());
        tx.setTransferType(payload.transferType());
        tx.setTransferAmount(payload.transferAmount());
        tx.setRawPayload(raw);
        if (payload.transactionDate() != null) {
            try { tx.setTransactionDate(LocalDateTime.parse(payload.transactionDate(),
                    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                    .atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toOffsetDateTime()); }
            catch (Exception ignored) { /* Preserve raw payload for reconciliation. */ }
        }
        if (roomAttempt != null) {
            tx.setAttemptId(roomAttempt.getId());
            tx.setRoomUtilityBill(roomAttempt.getBill());
            SepayReviewReason reason = roomUtilities.settle(roomAttempt, payload.transferAmount(), payload.id());
            if (reason != null) {
                review(tx, reason);
                return;
            }
            tx.setProcessingStatus(SepayTransactionStatus.MATCHED);
            transactions.saveAndFlush(tx);
            return;
        }
        if (billAttempt != null) {
            tx.setAttemptId(billAttempt.getId());
            tx.setBill(billAttempt.getBill());
            SepayReviewReason reason = billPayments.settle(billAttempt, payload.transferAmount(), payload.id());
            if (reason != null) { review(tx, reason); return; }
            tx.setProcessingStatus(SepayTransactionStatus.MATCHED);
            transactions.saveAndFlush(tx);
            return;
        }
        tx.setAttemptId(attempt.getId());
        tx.setRegistration(attempt.getRegistration());
        var registration = registrations.findLockedById(attempt.getRegistration().getId()).orElse(null);
        if (registration != null) registrationService.expireIfNeeded(registration);
        if (registration == null || registration.getStatus() != RegistrationStatus.PENDING_PAYMENT) {
            review(tx, registration != null && registration.getStatus() == RegistrationStatus.APPROVED
                    ? SepayReviewReason.ALREADY_PAID : SepayReviewReason.REGISTRATION_NOT_PENDING);
            return;
        }
        if (payload.transferAmount() != attempt.getAmountVnd()) {
            review(tx, SepayReviewReason.AMOUNT_MISMATCH); return;
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        attempt.setStatus(PaymentAttemptStatus.PAID);
        attempt.setPaidAt(now);
        attempt.setSepayTransaction(references.sepayTransaction(payload.id()));
        attempts.save(attempt);
        for (var other : attempts.findByRegistration_IdAndStatus(registration.getId(), PaymentAttemptStatus.PENDING)) {
            if (!other.getId().equals(attempt.getId())) {
                other.setStatus(PaymentAttemptStatus.EXPIRED);
                attempts.save(other);
            }
        }
        registrationService.confirmPaidBySepay(registration, attempt, payload.id());
        tx.setProcessingStatus(SepayTransactionStatus.MATCHED);
        transactions.saveAndFlush(tx);
        publisher.publish(registration.studentId(), new RegistrationPaymentEvent(registration.getId(),
                attempt.getId(), "PAID", RegistrationStatus.APPROVED.name(), now, attempt.getAmountVnd()));
    }

    /** Mã thanh toán của giao dịch nếu là tiền vào đúng tài khoản KTX; ngược lại null. */
    private String systemCode(SepayWebhookPayload payload) {
        if (!"in".equalsIgnoreCase(payload.transferType())
                || !properties.getBankAccountNumber().equals(payload.accountNumber())) return null;
        return extractCode(payload);
    }

    /** Mã thanh toán (tiền tố + 8 ký tự) trong nội dung chuyển khoản; không có thì null. */
    private String extractCode(SepayWebhookPayload payload) {
        String pattern = properties.getPaymentCodePrefix() + "[A-Z0-9]{8}";
        if (payload.code() != null && payload.code().toUpperCase(Locale.ROOT).matches(pattern))
            return payload.code().toUpperCase(Locale.ROOT);
        if (payload.content() == null) return null;
        var match = Pattern.compile("(?i)(?<![A-Z0-9])" + pattern + "(?![A-Z0-9])")
                .matcher(payload.content());
        return match.find() ? match.group().toUpperCase(Locale.ROOT) : null;
    }

    /** Đánh dấu giao dịch cần BQL xem xét kèm lý do. */
    private void review(SepayTransaction tx, SepayReviewReason reason) {
        tx.setProcessingStatus(SepayTransactionStatus.REVIEW_REQUIRED);
        tx.setReviewReason(reason);
        transactions.saveAndFlush(tx);
        notifier.staff("SEPAY", tx.getId().toString(), "REVIEW", "Giao dịch SePay cần đối soát",
                "Giao dịch " + tx.getId() + " cần kiểm tra: " + reason,
                NotifyKind.WARNING, NotificationPriority.IMPORTANT, "/payments");
    }
}
