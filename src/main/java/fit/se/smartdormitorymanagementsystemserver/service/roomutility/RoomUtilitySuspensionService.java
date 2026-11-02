package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.ServiceAction;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomServiceState;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityBillRepository;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import java.time.Instant;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tạm ngưng và khôi phục điện nước của phòng. Hệ thống KHÔNG điều khiển thiết bị: hệ thống chỉ đề
 * nghị, BQL thao tác ngoài thực tế rồi bấm xác nhận.
 *
 * <pre>
 * NORMAL ──(hết ân hạn, chưa đóng)──▶ SUSPENSION_PROPOSED ──(BQL: đã tạm ngưng)──▶ SUSPENDED
 *                                          │ (BQL: không tạm ngưng / phòng đóng tiền)   │ (phòng đóng tiền)
 *                                          ▼                                            ▼
 *                                        NORMAL ◀──(BQL: đã khôi phục)── RESTORE_REQUIRED
 * </pre>
 *
 * Trạng thái lưu theo từng hóa đơn nhưng việc cắt/mở là của cả phòng, nên khi phòng còn hóa đơn khác
 * đang bị tạm ngưng thì không yêu cầu khôi phục.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RoomUtilitySuspensionService {
    private final EntityReferenceResolver references;
  private final RoomUtilityBillRepository bills;
  private final RoomRepository rooms;
  private final RoomUtilityNotifier notifier;
  private final CurrentUserService current;

  /**
   * Gọi khi vừa ghi lỗi mà phòng vẫn chưa đóng. Cấu hình tắt tạm ngưng thì bỏ qua. Phòng đang bị tạm
   * ngưng vì hóa đơn khác thì hóa đơn này cũng ở trạng thái SUSPENDED luôn (không cắt lại lần nữa).
   */
  public void proposeAfterViolation(RoomUtilityBill b, Instant now) {
    if (!Boolean.TRUE.equals(b.getSuspensionEnabled()) || !b.isUnpaid()) return;
    if (b.currentServiceState() != RoomServiceState.NORMAL) return;
    b.setSuspensionProposedAt(now);
    if (otherSuspendedBill(b)) {
      b.setServiceState(RoomServiceState.SUSPENDED);
      b.setServiceSuspendedAt(now);
      b.setServiceNote("Phòng đang bị tạm ngưng vì hóa đơn kỳ trước chưa đóng.");
      return;
    }
    b.setServiceState(RoomServiceState.SUSPENSION_PROPOSED);
    notifier.notifyStaff(
        b,
        "SUSPENSION_PROPOSED",
        "Đề nghị tạm ngưng điện nước phòng " + b.getRoomCode(),
        "Phòng "
            + b.getRoomCode()
            + " đã hết ân hạn mà chưa đóng "
            + RoomUtilityNotifier.money(b.getAmount())
            + ". BQL tạm ngưng ngoài thực tế rồi bấm \"Xác nhận đã tạm ngưng\", hoặc chọn \"Không"
            + " tạm ngưng\" kèm lý do.");
  }

  /** BQL xác nhận đã tạm ngưng điện nước ngoài thực tế. */
  public RoomUtilityBill confirmSuspended(ServiceAction req) {
    var b = lockedBill(req.billId());
    if (!b.isUnpaid()) throw conflict("Phòng đã đóng tiền, không cần tạm ngưng");
    if (b.currentServiceState() != RoomServiceState.SUSPENSION_PROPOSED)
      throw conflict("Hóa đơn này không ở trạng thái chờ tạm ngưng");
    var now = Instant.now();
    b.setServiceState(RoomServiceState.SUSPENDED);
    b.setServiceSuspendedAt(now);
    record(b, req.note());
    notifier.notifyBill(
        b,
        "SERVICE_SUSPENDED",
        "Phòng đã bị tạm ngưng điện nước",
        "Phòng bị tạm ngưng điện nước do quá hạn đóng tiền. Đóng đủ tiền để được khôi phục.",
        false);
    notifier.audit("SUSPEND_ROOM_UTILITY_SERVICE", b.getId(), Map.of("note", b.getServiceNote()));
    return b;
  }

  /** BQL quyết định không tạm ngưng (ví dụ phòng đã hẹn đóng), bắt buộc ghi lý do. */
  public RoomUtilityBill skipSuspension(ServiceAction req) {
    var b = lockedBill(req.billId());
    if (b.currentServiceState() != RoomServiceState.SUSPENSION_PROPOSED)
      throw conflict("Hóa đơn này không ở trạng thái chờ tạm ngưng");
    b.setServiceState(RoomServiceState.NORMAL);
    record(b, req.note());
    notifier.audit("SKIP_ROOM_UTILITY_SUSPENSION", b.getId(), Map.of("note", b.getServiceNote()));
    return b;
  }

  /** BQL xác nhận đã khôi phục điện nước ngoài thực tế. */
  public RoomUtilityBill confirmRestored(ServiceAction req) {
    var b = lockedBill(req.billId());
    if (b.currentServiceState() != RoomServiceState.RESTORE_REQUIRED)
      throw conflict("Hóa đơn này không ở trạng thái cần khôi phục");
    b.setServiceState(RoomServiceState.NORMAL);
    b.setServiceRestoredAt(Instant.now());
    record(b, req.note());
    notifier.notifyBill(
        b,
        "SERVICE_RESTORED",
        "Phòng đã được khôi phục điện nước",
        "BQL đã khôi phục điện nước cho phòng.",
        false);
    notifier.audit("RESTORE_ROOM_UTILITY_SERVICE", b.getId(), Map.of("note", b.getServiceNote()));
    return b;
  }

  /**
   * Gọi khi hóa đơn vừa được thanh toán.
   *
   * <ul>
   *   <li>Đang chờ tạm ngưng: hủy đề nghị, báo BQL không cần tạm ngưng.
   *   <li>Đang tạm ngưng và phòng không còn hóa đơn nào khác bị tạm ngưng: yêu cầu BQL khôi phục.
   *   <li>Đang tạm ngưng nhưng phòng còn hóa đơn khác bị tạm ngưng: không yêu cầu khôi phục.
   * </ul>
   */
  public void onBillPaid(RoomUtilityBill b, Instant now) {
    switch (b.currentServiceState()) {
      case SUSPENSION_PROPOSED -> {
        b.setServiceState(RoomServiceState.NORMAL);
        b.setServiceNote("Phòng đã đóng tiền trước khi tạm ngưng.");
        notifier.notifyStaff(
            b,
            "SUSPENSION_CANCELLED",
            "Không cần tạm ngưng phòng " + b.getRoomCode(),
            "Phòng " + b.getRoomCode() + " đã đóng tiền, đề nghị tạm ngưng được hủy.");
      }
      case SUSPENDED -> {
        if (otherSuspendedBill(b)) {
          b.setServiceState(RoomServiceState.NORMAL);
          b.setServiceNote("Đã đóng kỳ này; phòng vẫn tạm ngưng vì hóa đơn khác chưa đóng.");
          return;
        }
        b.setServiceState(RoomServiceState.RESTORE_REQUIRED);
        b.setRestoreRequestedAt(now);
        notifier.notifyStaff(
            b,
            "RESTORE_REQUIRED",
            "Cần khôi phục điện nước phòng " + b.getRoomCode(),
            "Phòng "
                + b.getRoomCode()
                + " đã đóng đủ tiền. BQL khôi phục điện nước ngoài thực tế rồi bấm \"Xác nhận đã"
                + " khôi phục\".");
        notifier.notifyBill(
            b,
            "RESTORE_PENDING",
            "Phòng đã đóng tiền, đang chờ khôi phục điện nước",
            "BQL đã nhận yêu cầu khôi phục điện nước cho phòng.",
            false);
      }
      default -> {}
    }
  }

  /** Phòng còn hóa đơn chưa đóng khác đang ở trạng thái SUSPENDED. */
  private boolean otherSuspendedBill(RoomUtilityBill b) {
    return bills.findByRoom_IdOrderByPeriodToDesc(b.roomId()).stream()
        .anyMatch(
            other ->
                !other.getId().equals(b.getId())
                    && other.isUnpaid()
                    && other.currentServiceState() == RoomServiceState.SUSPENDED);
  }

  /** Hóa đơn điện nước theo id (yêu cầu nhân viên), khóa ghi. */
  private RoomUtilityBill lockedBill(String id) {
    current.requireStaff();
    var b =
        bills
            .findLockedById(id)
            .orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hóa đơn phòng"));
    rooms.findUtilityLockedById(b.roomId());
    return b;
  }

  /** Ghi người và thời điểm xử lý tạm ngưng/khôi phục điện nước. */
  private void record(RoomUtilityBill b, String note) {
    b.setServiceActionBy(references.user(current.getCurrentUserId()));
    b.setServiceNote(note.trim());
  }

  /** Lỗi 409 với thông điệp. */
  private static ApiException conflict(String text) {
    return new ApiException(HttpStatus.CONFLICT, text);
  }
}
