package fit.se.smartdormitorymanagementsystemserver.service.payment;

import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.PaymentQrResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.PaymentStatusResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentAttemptStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationService;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Thanh toán lệ phí đăng ký ở KTX qua QR SePay. */
@Service
public class RegistrationPaymentService {
    private final SepayProperties properties;
    private final RegistrationRepository registrations;
    private final RegistrationPaymentAttemptRepository attempts;
    private final CurrentUserService currentUser;
    private final RegistrationService registrationService;
    private final PaymentCodeGenerator codes;
    private final VietQrUrlBuilder qrUrls;

    /** Tạo dịch vụ thanh toán lệ phí đăng ký. */
    public RegistrationPaymentService(SepayProperties properties, RegistrationRepository registrations,
            RegistrationPaymentAttemptRepository attempts, CurrentUserService currentUser,
            RegistrationService registrationService, PaymentCodeGenerator codes, VietQrUrlBuilder qrUrls) {
        this.properties = properties;
        this.registrations = registrations;
        this.attempts = attempts;
        this.currentUser = currentUser;
        this.registrationService = registrationService;
        this.codes = codes;
        this.qrUrls = qrUrls;
    }

    /** Tạo (hoặc dùng lại) lượt QR cho đơn đăng ký đang chờ thanh toán của sinh viên. */
    @Transactional
    public PaymentQrResponse initPayment(String id) {
        return createQr(ownedLocked(id));
    }

    /** Nhân viên lấy mã QR của đơn để sinh viên quét tại quầy. */
    @Transactional
    public PaymentQrResponse initPaymentAtDesk(String id) {
        return createQr(locked(id));
    }

    /** Mã QR của đơn đang chờ thanh toán (đơn đã khóa ghi). */
    private PaymentQrResponse createQr(Registration registration) {
        requireEnabled();
        String id = registration.getId();
        registrationService.expireIfNeeded(registration);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (registration.getStatus() != RegistrationStatus.PENDING_PAYMENT)
            throw new ApiException(HttpStatus.CONFLICT, "Registration is not pending payment", "REGISTRATION_NOT_PENDING", null);
        if (registration.getPaymentDeadline() == null
                || !now.plusSeconds(properties.getQrMinRemainingSeconds()).isBefore(registration.getPaymentDeadline()))
            throw new ApiException(HttpStatus.CONFLICT, "Payment window closed", "PAYMENT_WINDOW_CLOSED", null);
        RegistrationPaymentAttempt attempt = attempts.findFirstByRegistration_IdOrderByCreatedAtDesc(id).orElse(null);
        if (attempt == null || attempt.getStatus() != PaymentAttemptStatus.PENDING
                || !attempt.getQrExpiresAt().isAfter(now.plusSeconds(30))) {
            expireAttemptsOf(registration);
            attempt = new RegistrationPaymentAttempt();
            attempt.setRegistration(registration);
            attempt.setPaymentCode(codes.next());
            attempt.setAmountVnd(registration.getTotalAmount().longValueExact());
            attempt.setQrExpiresAt(now.plusMinutes(properties.getQrTtlMinutes()).isBefore(registration.getPaymentDeadline())
                    ? now.plusMinutes(properties.getQrTtlMinutes()) : registration.getPaymentDeadline());
            attempt = attempts.save(attempt);
        }
        return new PaymentQrResponse(id, attempt.getId(), attempt.getPaymentCode(), attempt.getAmountVnd(),
                properties.getBankCode(), properties.getBankAccountNumber(), properties.getAccountHolder(),
                attempt.getPaymentCode(), qrUrls.build(attempt.getAmountVnd(), attempt.getPaymentCode()),
                attempt.getQrExpiresAt(), registration.getPaymentDeadline(), now,
                attempt.getStatus().name(), registration.getStatus().name());
    }

    /** Trạng thái thanh toán của đơn đăng ký (tự chuyển hết hạn nếu quá hạn thanh toán). */
    @Transactional
    public PaymentStatusResponse getStatus(String id) {
        return statusOf(ownedLocked(id));
    }

    /** Nhân viên theo dõi trạng thái thanh toán của đơn tại quầy. */
    @Transactional
    public PaymentStatusResponse getStatusAtDesk(String id) {
        return statusOf(locked(id));
    }

    /** Trạng thái thanh toán của đơn đã khóa ghi. */
    private PaymentStatusResponse statusOf(Registration registration) {
        String id = registration.getId();
        registrationService.expireIfNeeded(registration);
        var attempt = attempts.findFirstByRegistration_IdOrderByCreatedAtDesc(id).orElse(null);
        if (registration.getStatus() == RegistrationStatus.APPROVED) {
            attempt = attempts.findFirstByRegistration_IdAndStatusOrderByCreatedAtDesc(
                    id, PaymentAttemptStatus.PAID).orElse(attempt);
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        String status = attempt == null ? null : attempt.getStatus().name();
        if (attempt != null && attempt.getStatus() == PaymentAttemptStatus.PENDING
                && !attempt.getQrExpiresAt().isAfter(now)) status = PaymentAttemptStatus.EXPIRED.name();
        return new PaymentStatusResponse(id, registration.getStatus().name(),
                attempt == null ? null : attempt.getId(), attempt == null ? null : attempt.getPaymentCode(),
                status, attempt == null ? null : attempt.getQrExpiresAt(), registration.getPaymentDeadline(),
                attempt == null ? null : attempt.getPaidAt(), now);
    }

    /** Đánh dấu hết hạn mọi lượt QR đang chờ của đơn. */
    public void expireAttemptsOf(Registration registration) {
        for (var attempt : attempts.findByRegistration_IdAndStatus(registration.getId(), PaymentAttemptStatus.PENDING)) {
            attempt.setStatus(PaymentAttemptStatus.EXPIRED);
            attempts.save(attempt);
        }
    }

    /** Đơn đăng ký của sinh viên đang đăng nhập, khóa ghi. */
    private Registration ownedLocked(String id) {
        var student = currentUser.getCurrentStudent();
        Registration registration = locked(id);
        if (!registration.studentId().equals(student.getId()))
            throw new ApiException(HttpStatus.NOT_FOUND, "Registration not found");
        return registration;
    }

    /** Đơn đăng ký theo id, khóa ghi; không thấy thì 404. */
    private Registration locked(String id) {
        return registrations.findLockedById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Registration not found"));
    }

    /** Báo lỗi 503 nếu chưa bật SePay. */
    private void requireEnabled() {
        if (!properties.isEnabled()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SePay is not configured");
    }
}
