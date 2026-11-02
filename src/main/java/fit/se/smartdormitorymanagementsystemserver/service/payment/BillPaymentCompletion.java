package fit.se.smartdormitorymanagementsystemserver.service.payment;

import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BillSourceType;
import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import fit.se.smartdormitorymanagementsystemserver.repository.BillRepository;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import fit.se.smartdormitorymanagementsystemserver.service.BusinessNotifier;
import fit.se.smartdormitorymanagementsystemserver.service.RoomCheckoutRequestService;
import fit.se.smartdormitorymanagementsystemserver.service.RoomTransferRequestService;
import java.time.OffsetDateTime;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Việc cần làm khi một hoá đơn được xác nhận đã thanh toán: đổi trạng thái, báo sinh viên, ghi nhật ký
 * và đồng bộ yêu cầu chuyển phòng / trả phòng đang chờ tất toán. Không cần người đăng nhập.
 */
@Component
public class BillPaymentCompletion {
    public static final String SEPAY_PAYMENT_METHOD = "Chuyển khoản SePay";

    private final BillRepository bills;
    private final BusinessNotifier notifier;
    private final AuditLogService audit;
    private final RoomTransferRequestService roomTransfers;
    private final RoomCheckoutRequestService roomCheckouts;

    /** Tạo bộ hoàn tất thanh toán hóa đơn: cập nhật hóa đơn, thông báo, ghi nhật ký và đóng yêu cầu liên quan. */
    public BillPaymentCompletion(BillRepository bills, BusinessNotifier notifier, AuditLogService audit,
            RoomTransferRequestService roomTransfers, RoomCheckoutRequestService roomCheckouts) {
        this.bills = bills;
        this.notifier = notifier;
        this.audit = audit;
        this.roomTransfers = roomTransfers;
        this.roomCheckouts = roomCheckouts;
    }

    /** Gọi trong giao dịch đang giữ khoá hoá đơn. */
    public Bill completeBySepay(Bill bill, String paymentCode, long sepayTransactionId, OffsetDateTime paidAt) {
        BillStatus before = bill.getStatus();
        bill.setStatus(BillStatus.PAID);
        bill.setPaymentMethod(SEPAY_PAYMENT_METHOD);
        bill.setPaidAt(paidAt);
        Bill saved = bills.save(bill);
        notifier.student("BILL", saved.getId(), "PAID", saved.studentId(),
                "Thanh toán hóa đơn thành công", "Hóa đơn " + saved.getTitle() + " đã được thanh toán.",
                NotifyKind.SUCCESS, NotificationPriority.NORMAL, "/student/debts");
        audit.recordSuccessAfterCommit(
                AuditLogService.PAYMENT_CATEGORY,
                "THANH_TOAN_HOA_DON",
                "Thanh toán hóa đơn qua SePay",
                "BILL",
                saved.getId(),
                saved.getTitle(),
                Map.of("status", before.name()),
                Map.of("status", saved.getStatus().name(), "amount", saved.getAmount(), "paidAt", saved.getPaidAt()),
                null,
                Map.of(
                        "paymentMethod", SEPAY_PAYMENT_METHOD,
                        "paymentCode", paymentCode,
                        "sepayTransactionId", sepayTransactionId,
                        "billType", saved.getBillType().name(),
                        "sourceType", saved.getSourceType().name(),
                        "sourceId", saved.getSourceId()));
        BillResponse response = BillResponse.from(saved);
        if (saved.getSourceType() == BillSourceType.ROOM_TRANSFER_REQUEST) {
            roomTransfers.syncSettlementAfterPayment(saved.getSourceId());
        }
        // Mọi loại hoá đơn đều có thể là điều kiện cuối cùng để hoàn tất yêu cầu trả phòng đang chờ tất toán.
        roomCheckouts.syncSettlementAfterPayment(response, saved.studentId(), null);
        return saved;
    }
}
