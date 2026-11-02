package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.RefundSource;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.service.refund.RefundEntry;
import fit.se.smartdormitorymanagementsystemserver.service.refund.RefundLogService;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Ghi nhật ký hoàn tiền (bảng refund_log), nhật ký hệ thống và thông báo hoàn tiền thành công cho sinh viên + admin
 * — dùng chung cho trả phòng và chuyển phòng. Gọi trong cùng transaction với việc xác nhận hoàn tiền: nhật ký hoàn
 * tiền rollback cùng nghiệp vụ; audit và thông báo chỉ phát sau khi commit. */
@Component
public class RefundRecordingSupport {
    public static final String CHECKOUT_SOURCE = "ROOM_CHECKOUT";
    public static final String TRANSFER_SOURCE = "ROOM_TRANSFER";

    private final AuditLogService auditLogService;
    private final BusinessNotifier notifier;
    private final StudentRepository studentRepository;
    private final RefundLogService refundLogs;

    /** Tạo bộ ghi nhận hoàn trả (sổ hoàn trả, nhật ký, thông báo). */
    public RefundRecordingSupport(
            AuditLogService auditLogService,
            BusinessNotifier notifier,
            StudentRepository studentRepository,
            RefundLogService refundLogs) {
        this.auditLogService = auditLogService;
        this.notifier = notifier;
        this.studentRepository = studentRepository;
        this.refundLogs = refundLogs;
    }

    /** Ghi sổ hoàn trả, ghi nhật ký thao tác và thông báo cho sinh viên. */
    public void record(RefundEntry entry) {
        var log = refundLogs.record(entry);
        Student student = studentRepository.findById(entry.studentId()).orElse(null);
        String studentLabel = student != null
                ? student.getFullName() + " (" + student.getStudentCode() + ")"
                : entry.studentId();
        boolean checkout = entry.source() == RefundSource.ROOM_CHECKOUT;
        String source = entry.source().name();
        String requestId = entry.requestId();

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("refundCode", log.getRefundCode());
        metadata.put("amount", log.getAmount());
        metadata.put("proofCount", entry.proofAttachmentIds() == null ? 0 : entry.proofAttachmentIds().size());
        metadata.put("refundedAt", entry.refundedAt().toString());
        metadata.put("refundedBy", log.getRefundedByUsername());
        metadata.put("studentId", entry.studentId());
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
                Map.of("refundConfirmed", true, "amount", log.getAmount()),
                entry.actor(),
                metadata);

        String amountText = log.getAmount().toPlainString() + "đ";
        String studentPath = checkout
                ? "/student/requests?kind=roomCheckout&id=" + requestId
                : "/student/requests?kind=roomTransfer&id=" + requestId;
        String staffPath = checkout
                ? "/requests/room-checkouts?id=" + requestId
                : "/requests/room-transfers?id=" + requestId;
        notifier.student(source, requestId, "REFUNDED", entry.studentId(),
                "Hoàn tiền thành công",
                "KTX đã hoàn " + amountText + (checkout ? " tiền thuê phòng" : " tiền chênh lệch phòng")
                        + " vào tài khoản của bạn (mã " + log.getRefundCode() + ").",
                NotifyKind.SUCCESS, NotificationPriority.IMPORTANT, studentPath);
        notifier.admins(source, requestId, "REFUNDED",
                "Hoàn tiền thành công",
                (entry.actor() == null ? log.getRefundedByUsername() : entry.actor().getFullName())
                        + " đã hoàn " + amountText + " cho sinh viên " + studentLabel
                        + " (mã " + log.getRefundCode() + ").",
                NotifyKind.SUCCESS, NotificationPriority.NORMAL, staffPath);
    }
}
