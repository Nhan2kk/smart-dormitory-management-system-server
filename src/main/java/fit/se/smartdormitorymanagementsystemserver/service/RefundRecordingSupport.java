package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Ghi nhật ký (ai hoàn tiền, lúc nào) và thông báo hoàn tiền thành công cho sinh viên + admin — dùng chung cho trả phòng
 * và chuyển phòng. Gọi trong cùng transaction với việc xác nhận hoàn tiền: log và thông báo chỉ phát sau khi commit. */
@Component
public class RefundRecordingSupport {
    public static final String CHECKOUT_SOURCE = "ROOM_CHECKOUT";
    public static final String TRANSFER_SOURCE = "ROOM_TRANSFER";

    private final AuditLogService auditLogService;
    private final BusinessNotifier notifier;
    private final StudentRepository studentRepository;

    public RefundRecordingSupport(
            AuditLogService auditLogService, BusinessNotifier notifier, StudentRepository studentRepository) {
        this.auditLogService = auditLogService;
        this.notifier = notifier;
        this.studentRepository = studentRepository;
    }

    public void record(
            String source,
            String requestId,
            String studentId,
            BigDecimal amount,
            int proofCount,
            User actor,
            OffsetDateTime refundedAt) {
        Student student = studentRepository.findById(studentId).orElse(null);
        String studentLabel = student != null ? student.getFullName() + " (" + student.getStudentCode() + ")" : studentId;
        boolean checkout = CHECKOUT_SOURCE.equals(source);

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("amount", amount);
        metadata.put("proofCount", proofCount);
        metadata.put("refundedAt", refundedAt.toString());
        metadata.put("refundedBy", actor.getUsername());
        metadata.put("studentId", studentId);
        if (student != null) {
            metadata.put("bankName", student.getBankName() == null ? "" : student.getBankName());
            metadata.put("accountNumber", student.getAccountNumber() == null ? "" : student.getAccountNumber());
        }
        auditLogService.recordSuccessAfterCommit(
                AuditLogService.REFUND_CATEGORY,
                checkout ? "HOAN_TIEN_TRA_PHONG" : "HOAN_TIEN_CHUYEN_PHONG",
                checkout ? "Hoàn tiền khi trả phòng" : "Hoàn tiền chênh lệch khi chuyển phòng",
                source,
                requestId,
                studentLabel,
                Map.of("refundConfirmed", false),
                Map.of("refundConfirmed", true, "amount", amount),
                actor,
                metadata);

        String amountText = amount.toPlainString() + "đ";
        String studentPath = checkout
                ? "/student/requests?kind=roomCheckout&id=" + requestId
                : "/student/requests?kind=roomTransfer&id=" + requestId;
        String staffPath = checkout
                ? "/requests/room-checkouts?id=" + requestId
                : "/requests/room-transfers?id=" + requestId;
        notifier.student(source, requestId, "REFUNDED", studentId,
                "Hoàn tiền thành công",
                "KTX đã hoàn " + amountText + (checkout ? " tiền thuê phòng" : " tiền chênh lệch phòng")
                        + " vào tài khoản của bạn.",
                NotifyKind.SUCCESS, NotificationPriority.IMPORTANT, studentPath);
        notifier.admins(source, requestId, "REFUNDED",
                "Hoàn tiền thành công",
                actor.getFullName() + " đã hoàn " + amountText + " cho sinh viên " + studentLabel + ".",
                NotifyKind.SUCCESS, NotificationPriority.NORMAL, staffPath);
    }
}
