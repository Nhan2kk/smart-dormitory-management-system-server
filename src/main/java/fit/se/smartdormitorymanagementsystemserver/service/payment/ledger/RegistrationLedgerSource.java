package fit.se.smartdormitorymanagementsystemserver.service.payment.ledger;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentAttemptStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentLedgerStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Phí đăng ký KTX: đơn đang chờ thanh toán (chưa thu / quá hạn) và đơn đã thanh toán. */
@Component
public class RegistrationLedgerSource implements PaymentLedgerSource {
    private final SnapshotLocationResolver locations;

    /** Đơn phải/đã thanh toán; gồm cả đơn đã hoàn tất (sinh viên đã trả phòng) vì lệ phí đó vẫn là khoản đã thu. */
    private static final List<RegistrationStatus> PAYABLE = List.of(RegistrationStatus.PENDING_PAYMENT,
            RegistrationStatus.PAID, RegistrationStatus.APPROVED, RegistrationStatus.COMPLETED);

    private final RegistrationRepository registrations;
    private final RegistrationPaymentAttemptRepository attempts;
    private final PaymentStudentDirectory directory;

    /** Nguồn sổ thu từ lệ phí đăng ký ở KTX. */
    public RegistrationLedgerSource(SnapshotLocationResolver locations, RegistrationRepository registrations,
            RegistrationPaymentAttemptRepository attempts, PaymentStudentDirectory directory) {
        this.locations = locations;
        this.registrations = registrations;
        this.attempts = attempts;
        this.directory = directory;
    }

    /** Lệ phí của mọi đơn ở trạng thái phải/đã thanh toán dạng dòng sổ thu. */
    @Override
    public List<PaymentLedgerEntry> load() {
        return toEntries(registrations.findByStatusIn(PAYABLE));
    }

    /** Lệ phí đăng ký của một sinh viên dạng dòng sổ thu. */
    @Override
    public List<PaymentLedgerEntry> loadForStudent(String studentId) {
        return toEntries(registrations.findByStudent_IdAndStatusIn(studentId, PAYABLE));
    }

    /** Chuyển đơn đăng ký thành dòng sổ thu (nạp sinh viên và lượt QR theo lô). */
    private List<PaymentLedgerEntry> toEntries(List<Registration> rows) {
        if (rows.isEmpty()) return List.of();
        locations.prefetch(rows.stream().map(Registration::getLocationSnapshot).toList());
        Map<String, RegistrationPaymentAttempt> paidAttempts = attempts.findByStatus(PaymentAttemptStatus.PAID)
                .stream()
                .collect(Collectors.toMap(attempt -> attempt.getRegistration().getId(), Function.identity(),
                        (first, second) -> first));
        Map<String, Student> students = directory.students(
                rows.stream().map(Registration::studentId).distinct().toList());
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return rows.stream()
                .map(row -> toEntry(row, students.get(row.studentId()), paidAttempts.get(row.getId()), now))
                .toList();
    }

    /** Một dòng sổ thu từ đơn: số tiền, hạn thanh toán, trạng thái. */
    private PaymentLedgerEntry toEntry(Registration row, Student student, RegistrationPaymentAttempt attempt,
            OffsetDateTime now) {
        boolean paid = row.getStatus() != RegistrationStatus.PENDING_PAYMENT;
        PaymentLedgerStatus status = paid ? PaymentLedgerStatus.PAID
                : row.getPaymentDeadline() != null && row.getPaymentDeadline().isBefore(now)
                        ? PaymentLedgerStatus.OVERDUE
                        : PaymentLedgerStatus.UNPAID;
        OffsetDateTime paidAt = !paid ? null
                : attempt != null && attempt.getPaidAt() != null ? attempt.getPaidAt()
                : row.getPaidAt() != null ? row.getPaidAt() : row.getProcessedAt();
        // Đơn duyệt trước khi có SePay không có lần thanh toán QR: phương thức "khác".
        String method = !paid ? null : attempt != null ? "transfer" : "other";
        String transactionCode = attempt != null && attempt.sepayTransactionId() != null
                ? String.valueOf(attempt.sepayTransactionId()) : row.getId();
        return new PaymentLedgerEntry(
                row.getId(),
                "REGISTRATION",
                row.getId(),
                "Phí đăng ký KTX phòng " + row.getRoom().getCode() + ", giường " + row.getBed().getCode(),
                row.studentId(),
                student == null ? null : student.getStudentCode(),
                student == null ? null : student.getFullName(),
                row.getRoom().getCode(),
                locations.building(row.getLocationSnapshot()).getName(),
                "registration",
                row.getTotalAmount().longValue(),
                row.getCreatedAt(),
                row.getPaymentDeadline(),
                status,
                paidAt,
                method,
                transactionCode,
                attempt == null ? null : attempt.getPaymentCode());
    }
}
