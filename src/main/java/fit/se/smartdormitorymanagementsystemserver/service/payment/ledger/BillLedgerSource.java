package fit.se.smartdormitorymanagementsystemserver.service.payment.ledger;

import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentLedgerStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.BillRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Hoá đơn phát sinh (sửa chữa, tất toán trả phòng, tất toán chuyển phòng); bỏ hoá đơn đã huỷ. */
@Component
public class BillLedgerSource implements PaymentLedgerSource {
    private final BillRepository bills;
    private final PaymentStudentDirectory directory;

    public BillLedgerSource(BillRepository bills, PaymentStudentDirectory directory) {
        this.bills = bills;
        this.directory = directory;
    }

    @Override
    public List<PaymentLedgerEntry> load() {
        List<Bill> rows = bills.findAll().stream()
                .filter(bill -> bill.getStatus() != BillStatus.CANCELLED)
                .toList();
        List<String> studentIds = rows.stream().map(Bill::getStudentId).distinct().toList();
        Map<String, Student> students = directory.students(studentIds);
        Map<String, Registration> placements = directory.placements(studentIds);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return rows.stream()
                .map(bill -> toEntry(bill, students.get(bill.getStudentId()), placements.get(bill.getStudentId()), now))
                .toList();
    }

    private PaymentLedgerEntry toEntry(Bill bill, Student student, Registration placement, OffsetDateTime now) {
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
                bill.getStudentId(),
                bill.getStudentCode() != null ? bill.getStudentCode()
                        : student == null ? null : student.getStudentCode(),
                bill.getStudentName() != null ? bill.getStudentName()
                        : student == null ? null : student.getFullName(),
                room,
                placement == null ? null : placement.getBuilding().getName(),
                bill.getBillType().toWireValue(),
                bill.getAmount().longValue(),
                bill.getCreatedAt(),
                bill.getDueDate(),
                status,
                paid ? bill.getPaidAt() : null,
                paid ? method(bill.getPaymentMethod()) : null,
                bill.getId(),
                bill.getPaymentMethod());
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
