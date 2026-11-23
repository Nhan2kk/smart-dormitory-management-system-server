package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.service.DormSettlementService;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityBillRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hai thông báo theo thời gian của một hóa đơn chưa đóng. Scheduler gọi {@link #advance} mỗi phút;
 * mỗi thông báo chỉ gửi một lần (dựa trên các cột *NotifiedAt).
 *
 * <ol>
 *   <li>Tới ngày nhắc: nhắc cả phòng sắp tới hạn thanh toán.
 *   <li>Hết thời gian được đóng trễ: chuyển hóa đơn sang quá hạn, báo phòng và BQL.
 * </ol>
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RoomUtilityReminderService {
  private final RoomUtilityBillRepository bills;
  private final RoomUtilityNotifier notifier;
  private final DormSettlementService dormSettlement;

  /** Xử lý các mốc của hóa đơn đã tới tại thời điểm {@code now}. */
  public void advance(String billId, Instant now) {
    var b = bills.findLockedById(billId).orElseThrow();
    if (b.isUnpaid()) {
      remindBeforeDue(b, now);
      markOverdue(b, now);
    }
    b.refreshStage();
  }

  /** Tới ngày nhắc mà chưa qua hạn thanh toán: nhắc cả phòng (một lần). */
  private void remindBeforeDue(RoomUtilityBill b, Instant now) {
    if (b.getDueSoonNotifiedAt() != null
        || b.getDueSoonAt() == null
        || now.isBefore(b.getDueSoonAt())
        || !now.isBefore(b.getDueAt())) return;
    b.setDueSoonNotifiedAt(now);
    notifier.notifyBill(
        b,
        "DUE_SOON",
        "Sắp tới hạn đóng tiền điện nước",
        "Hạn thanh toán "
            + RoomUtilityNotifier.money(b.getAmount())
            + " là "
            + RoomUtilityNotifier.TIME.format(b.getDueAt())
            + ". Được đóng trễ tới "
            + RoomUtilityNotifier.TIME.format(b.lateUntil())
            + ", sau đó hóa đơn sẽ bị tính quá hạn.",
        true);
  }

  /** Hết thời gian được đóng trễ: chuyển OVERDUE, báo phòng và BQL (một lần). */
  private void markOverdue(RoomUtilityBill b, Instant now) {
    if (now.isBefore(b.lateUntil())) return;
    b.setStatus(RoomUtilityBill.STATUS_OVERDUE);
    // Hóa đơn quá hạn: thành viên của kỳ bị ghi "Chưa hoàn tất công nợ" (chặn đăng ký lại KTX tới khi đóng).
    dormSettlement.markUnsettledForOverdueUtility(
        java.util.Arrays.stream(b.getMemberIds().split(",")).filter(s -> !s.isBlank()).distinct().toList());
    if (b.getOverdueNotifiedAt() != null) return;
    b.setOverdueNotifiedAt(now);
    notifier.notifyBill(
        b,
        "OVERDUE",
        "Hóa đơn điện nước đã quá hạn",
        "Phòng chưa đóng "
            + RoomUtilityNotifier.money(b.getAmount())
            + " dù đã hết thời gian được đóng trễ. Hãy đóng ngay hoặc liên hệ BQL.",
        true);
    notifier.notifyStaff(
        b,
        "STAFF_OVERDUE",
        "Phòng quá hạn đóng điện nước",
        "Phòng "
            + b.getRoomCode()
            + " chưa đóng "
            + RoomUtilityNotifier.money(b.getAmount())
            + ", hạn thanh toán "
            + RoomUtilityNotifier.TIME.format(b.getDueAt())
            + ", hết hạn đóng trễ "
            + RoomUtilityNotifier.TIME.format(b.lateUntil())
            + ".");
  }
}
