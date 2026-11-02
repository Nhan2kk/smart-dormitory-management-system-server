package fit.se.smartdormitorymanagementsystemserver.service.payment;

import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.BillPaymentQrResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.BillPaymentStatusResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentAttemptStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import fit.se.smartdormitorymanagementsystemserver.models.BillPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.repository.BillPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BillRepository;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tạo/lấy QR SePay để sinh viên trả hoá đơn phát sinh. Mỗi QR hiệu lực {@code qrTtlMinutes} phút; hết hạn
 * thì tạo mã mới. Chỉ webhook SePay đã xác thực mới chuyển hoá đơn sang đã thanh toán.
 */
@Service
public class BillPaymentService {
    private final SepayProperties properties;
    private final BillRepository bills;
    private final BillPaymentAttemptRepository attempts;
    private final CurrentUserService currentUser;
    private final PaymentCodeGenerator codes;
    private final VietQrUrlBuilder qrUrls;

    /** Tạo dịch vụ thanh toán hóa đơn qua QR SePay. */
    public BillPaymentService(SepayProperties properties, BillRepository bills, BillPaymentAttemptRepository attempts,
            CurrentUserService currentUser, PaymentCodeGenerator codes, VietQrUrlBuilder qrUrls) {
        this.properties = properties;
        this.bills = bills;
        this.attempts = attempts;
        this.currentUser = currentUser;
        this.codes = codes;
        this.qrUrls = qrUrls;
    }

    /** Tạo (hoặc dùng lại) lượt thanh toán QR cho hóa đơn của sinh viên đang đăng nhập. */
    @Transactional
    public BillPaymentQrResponse initPayment(String billId) {
        if (!properties.isEnabled()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SePay is not configured");
        Bill bill = ownedLocked(billId);
        if (!payable(bill)) {
            throw new ApiException(HttpStatus.CONFLICT, "Hoá đơn không ở trạng thái chờ thanh toán", "BILL_NOT_PAYABLE", null);
        }
        long amount = amountOf(bill);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        BillPaymentAttempt attempt = attempts.findFirstByBill_IdOrderByCreatedAtDesc(billId).orElse(null);
        // Dùng lại QR còn hạn; số tiền hoá đơn có thể đổi (cấn trừ khi trả phòng) thì phải tạo mã mới.
        if (attempt == null || attempt.getStatus() != PaymentAttemptStatus.PENDING
                || !attempt.getQrExpiresAt().isAfter(now.plusSeconds(30)) || attempt.getAmountVnd() != amount) {
            expireAttemptsOf(bill);
            attempt = new BillPaymentAttempt();
            attempt.setBill(bill);
            attempt.setPaymentCode(codes.next());
            attempt.setAmountVnd(amount);
            attempt.setQrExpiresAt(now.plusMinutes(properties.getQrTtlMinutes()));
            attempt = attempts.save(attempt);
        }
        return new BillPaymentQrResponse(billId, attempt.getId(), attempt.getPaymentCode(), attempt.getAmountVnd(),
                properties.getBankCode(), properties.getBankAccountNumber(), properties.getAccountHolder(),
                attempt.getPaymentCode(), qrUrls.build(attempt.getAmountVnd(), attempt.getPaymentCode()),
                attempt.getQrExpiresAt(), now, attempt.getStatus().name(), bill.getStatus().name());
    }

    /** Trạng thái thanh toán hóa đơn và lượt QR gần nhất. */
    @Transactional(readOnly = true)
    public BillPaymentStatusResponse getStatus(String billId) {
        Bill bill = owned(billId);
        BillPaymentAttempt attempt = bill.getStatus() == BillStatus.PAID
                ? attempts.findByBill_IdAndStatus(billId, PaymentAttemptStatus.PAID).stream().findFirst()
                        .or(() -> attempts.findFirstByBill_IdOrderByCreatedAtDesc(billId)).orElse(null)
                : attempts.findFirstByBill_IdOrderByCreatedAtDesc(billId).orElse(null);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        String attemptStatus = attempt == null ? null : attempt.getStatus().name();
        if (attempt != null && attempt.getStatus() == PaymentAttemptStatus.PENDING
                && !attempt.getQrExpiresAt().isAfter(now)) {
            attemptStatus = PaymentAttemptStatus.EXPIRED.name();
        }
        return new BillPaymentStatusResponse(billId, bill.getStatus().name(),
                attempt == null ? null : attempt.getId(), attempt == null ? null : attempt.getPaymentCode(),
                attemptStatus, attempt == null ? null : attempt.getQrExpiresAt(),
                bill.getPaidAt(), now);
    }

    /** Đánh dấu hết hạn mọi lượt QR đang chờ của hóa đơn. */
    public void expireAttemptsOf(Bill bill) {
        for (BillPaymentAttempt attempt : attempts.findByBill_IdAndStatus(bill.getId(), PaymentAttemptStatus.PENDING)) {
            attempt.setStatus(PaymentAttemptStatus.EXPIRED);
            attempts.save(attempt);
        }
    }

    /** Hóa đơn còn thanh toán được (chờ hoặc từng lỗi). */
    public static boolean payable(Bill bill) {
        return bill.getStatus() == BillStatus.PENDING || bill.getStatus() == BillStatus.FAILED;
    }

    /** Số tiền nguyên (VNĐ) của hóa đơn; không phải số nguyên thì báo lỗi. */
    private long amountOf(Bill bill) {
        try {
            long amount = bill.getAmount().longValueExact();
            if (amount <= 0) throw new ArithmeticException();
            return amount;
        } catch (ArithmeticException error) {
            throw new ApiException(HttpStatus.CONFLICT, "Số tiền hoá đơn không hợp lệ để thanh toán");
        }
    }

    /** Hóa đơn của sinh viên đang đăng nhập, khóa ghi. */
    private Bill ownedLocked(String billId) {
        Bill bill = bills.findLockedById(billId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hoá đơn"));
        return requireOwner(bill);
    }

    /** Hóa đơn của sinh viên đang đăng nhập. */
    private Bill owned(String billId) {
        Bill bill = bills.findById(billId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hoá đơn"));
        return requireOwner(bill);
    }

    /** Báo lỗi 403 nếu hóa đơn không thuộc sinh viên đang đăng nhập. */
    private Bill requireOwner(Bill bill) {
        if (!bill.studentId().equals(currentUser.getCurrentStudent().getId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hoá đơn");
        }
        return bill;
    }
}
