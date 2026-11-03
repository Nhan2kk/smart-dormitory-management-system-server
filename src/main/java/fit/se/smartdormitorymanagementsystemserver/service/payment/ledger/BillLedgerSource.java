package fit.se.smartdormitorymanagementsystemserver.service.payment.ledger;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentAttemptStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentLedgerStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import fit.se.smartdormitorymanagementsystemserver.models.BillPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.BillPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BillRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Hoá đơn phát sinh (sửa chữa, tất toán trả phòng, tất toán chuyển phòng); bỏ hoá đơn đã huỷ. */
@Component
public class BillLedgerSource implements PaymentLedgerSource {
    private final SnapshotLocationResolver locations;

    private final BillRepository bills;
    private final BillPaymentAttemptRepository attempts;
    private final PaymentStudentDirectory directory;

    /** Nguồn sổ thu từ hóa đơn (bồi thường, quyết toán). */
    public BillLedgerSource(SnapshotLocationResolver locations, BillRepository bills, BillPaymentAttemptRepository attempts,
            PaymentStudentDirectory directory) {
        this.locations = locations;
        this.bills = bills;
        this.attempts = attempts;
        this.directory = directory;
    }

    /** Mọi hóa đơn chưa hủy dạng dòng sổ thu. */
    @Override
    public List<PaymentLedgerEntry> load() {
        return toEntries(bills.findAll());
    }

    /** Hóa đơn chưa hủy của một sinh viên dạng dòng sổ thu. */
    @Override
    public List<PaymentLedgerEntry> loadForStudent(String studentId) {
        return toEntries(bills.findByStudent_Id(studentId));
    }

    /** Chuyển hóa đơn thành dòng sổ thu (nạp sinh viên, phòng, lượt QR theo lô). */
    private List<PaymentLedgerEntry> toEntries(List<Bill> all) {
        List<Bill> rows = all.stream().filter(bill -> bill.getStatus() != BillStatus.CANCELLED).toList();
        if (rows.isEmpty()) return List.of();
        Map<String, BillPaymentAttempt> paidAttempts = attempts.findByStatus(PaymentAttemptStatus.PAID).stream()
                .collect(Collectors.toMap(attempt -> attempt.getBill().getId(), Function.identity(),
                        (first, second) -> first));
        List<String> studentIds = rows.stream().map(Bill::studentId).distinct().toList();
        Map<String, Student> students = directory.students(studentIds);
        Map<String, Registration> placements = directory.placements(studentIds);
        locations.prefetch(placements.values().stream().map(Registration::getLocationSnapshot).toList());
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return rows.stream()
                .map(bill -> toEntry(bill, students.get(bill.studentId()), placements.get(bill.studentId()),
                        paidAttempts.get(bill.getId()), now))
                .toList();
    }

    /** Một dòng sổ thu từ hóa đơn: số tiền, hạn, trạng thái (quá hạn nếu chưa trả mà đã qua hạn). */
    private PaymentLedgerEntry toEntry(Bill bill, Student student, Registration placement, BillPaymentAttempt attempt,
            OffsetDateTime now) {
        boolean paid = bill.getStatus() == BillStatus.PAID;
        PaymentLedgerStatus status = paid ? PaymentLedgerStatus.PAID
                : bill.getDueDate() != null && bill.getDueDate().isBefore(now)
                        ? PaymentLedgerStatus.OVERDUE
                        : PaymentLedgerStatus.UNPAID;
        String room = placement != null ? placement.getRoom().getCode()
                : student == null ? null : student.getRoomNumber();
        return new PaymentLedgerEntry(
                bill.getId(),
                "BILL",
                bill.getId(),
                bill.getTitle(),
                bill.studentId(),
                bill.getStudentCode() != null ? bill.getStudentCode()
                        : student == null ? null : student.getStudentCode(),
                bill.getStudentName() != null ? bill.getStudentName()
                        : student == null ? null : student.getFullName(),
                room,
                placement == null ? null : locations.building(placement.getLocationSnapshot()).getName(),
                bill.getBillType().toWireValue(),
                bill.getAmount().longValue(),
                bill.getCreatedAt(),
                bill.getDueDate(),
                status,
                paid ? bill.getPaidAt() : null,
                paid ? attempt != null ? "transfer" : method(bill.getPaymentMethod()) : null,
                attempt != null && attempt.sepayTransactionId() != null
                        ? String.valueOf(attempt.sepayTransactionId()) : bill.getId(),
                attempt != null ? attempt.getPaymentCode() : bill.getPaymentMethod());
    }

    /** Phương thức trên hoá đơn là chuỗi tự do; gom về nhóm hiển thị. */
    private String method(String raw) {
        if (raw == null) return "other";
        String value = raw.toLowerCase(Locale.ROOT);
        if (value.contains("cash") || value.contains("tien_mat") || value.contains("tiền mặt")) return "cash";
        if (value.contains("transfer") || value.contains("bank") || value.contains("qr")
                || value.contains("sepay") || value.contains("chuyen") || value.contains("chuyển")) return "transfer";
        return "other";
    }
}
