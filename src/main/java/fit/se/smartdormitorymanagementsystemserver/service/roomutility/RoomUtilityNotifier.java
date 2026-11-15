package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityNotification;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityNotificationRepository;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.*;
import fit.se.smartdormitorymanagementsystemserver.service.RoomUtilityNotificationService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Ghi thông báo điện nước vào outbox (cùng transaction với thay đổi nghiệp vụ) và ghi audit. Worker
 * RoomUtilityNotificationService gửi đi sau. Mỗi thông báo có ID ổn định nên quét lại không gửi trùng.
 */
@Component
@RequiredArgsConstructor
public class RoomUtilityNotifier {
    private final EntityReferenceResolver references;
  /** Định dạng giờ hiển thị trong nội dung thông báo. */
  public static final DateTimeFormatter TIME =
      DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy").withZone(BillMilestoneCalculator.ZONE);

  public static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(BillMilestoneCalculator.ZONE);

  /** Đường dẫn mở khi bấm thông báo. */
  public static final String STUDENT_PATH = "/student/utilities";

  public static final String STAFF_PATH = "/utilities/room-bills";

  private static final Logger log = LoggerFactory.getLogger(RoomUtilityNotifier.class);

  private final RoomUtilityNotificationRepository outbox;
  private final RoomUtilityNotificationService delivery;
  private final RoomUtilityDirectory directory;
  private final AuditLogService audit;
  private final CurrentUserService current;

  /** Định dạng tiền Việt Nam: 250.000 ₫. */
  public static String money(BigDecimal value) {
    return String.format(Locale.ROOT, "%,d", value.longValue()).replace(',', '.') + " ₫";
  }

  /**
   * Ghi một thông báo vào outbox. Đã có ID này thì bỏ qua.
   *
   * @param reminder true nếu là lời nhắc đóng tiền: worker bỏ qua khi hóa đơn đã thanh toán
   */
  public void enqueue(
      String id,
      Collection<String> recipients,
      String title,
      String text,
      String path,
      String billId,
      boolean reminder) {
    if (outbox.existsById(id)) return;
    var n = new RoomUtilityNotification();
    n.setId(id);
    n.setRecipientIds(String.join(",", recipients));
    n.setTitle(title);
    n.setContent(text);
    n.setTargetPath(path);
    n.setBill(references.roomUtilityBill(billId));
    n.setReminder(reminder);
    n.setCreatedAt(Instant.now());
    outbox.save(n);
  }

  /** ID sự kiện của một hóa đơn: ROOM_UTILITY:{billId}:{event}. */
  public static String eventId(RoomUtilityBill b, String event) {
    return "ROOM_UTILITY:" + b.getId() + ":" + event;
  }

  /**
   * Báo cho thành viên của kỳ và thành viên đang ở phòng, kèm tóm tắt hóa đơn ở cuối nội dung.
   *
   * @param lead câu mở đầu (có thể null)
   * @param reminder true nếu là lời nhắc đóng tiền
   */
  public void notifyBill(
      RoomUtilityBill b, String event, String title, String lead, boolean reminder) {
    enqueue(
        eventId(b, event),
        directory.billRecipients(b),
        title,
        (lead == null ? "" : lead + " ") + summary(b),
        STUDENT_PATH,
        b.getId(),
        reminder);
  }

  /** Báo cho một nhóm sinh viên cụ thể của hóa đơn. */
  public void notifyStudents(
      RoomUtilityBill b, String event, Collection<String> ids, String title, String text) {
    enqueue(eventId(b, event), ids, title, text, STUDENT_PATH, b.getId(), false);
  }

  /** Báo cho toàn bộ BQL. */
  public void notifyStaff(RoomUtilityBill b, String event, String title, String text) {
    enqueue(eventId(b, event), directory.staffIds(), title, text, STAFF_PATH, b.getId(), false);
  }

  /** Báo ngay cho thành viên đang ở phòng, không gắn hóa đơn. */
  public void notifyRoom(String roomId, String event, String title, String text) {
    notifyStudentsNow(event, directory.members(roomId), title, text);
  }

  /**
   * Báo ngay (không chờ lượt quét outbox 1 phút) cho một nhóm sinh viên, không gắn hóa đơn: ghi outbox
   * trong giao dịch hiện tại rồi gửi ngay sau khi commit. Gửi lỗi thì scheduler gửi lại sau.
   */
  public void notifyStudentsNow(String event, Collection<String> ids, String title, String text) {
    var recipients = ids.stream().filter(Objects::nonNull).distinct().toList();
    if (recipients.isEmpty()) return;
    String id = "ROOM_UTILITY:" + event;
    enqueue(id, recipients, title, text, STUDENT_PATH, null, false);
    afterCommit(
        () -> {
          try {
            delivery.deliverNow(id);
          } catch (RuntimeException error) {
            log.warn("Room utility notification {} will be retried by the scheduler", id, error);
          }
        });
  }

  /** Chạy sau khi giao dịch commit; không có giao dịch thì chạy ngay. */
  private static void afterCommit(Runnable task) {
    if (TransactionSynchronizationManager.isActualTransactionActive()
        && TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              task.run();
            }
          });
    } else task.run();
  }

  /** "Phòng A101 · kỳ 01/10/2026 – 01/11/2026 · tổng 250.000 ₫ · hạn 23:59 10/11/2026 · ..." */
  public String summary(RoomUtilityBill b) {
    return "Phòng "
        + b.getRoomCode()
        + " · kỳ "
        + DAY.format(b.getPeriodFrom())
        + " – "
        + DAY.format(b.getPeriodTo())
        + " · tổng "
        + money(b.getAmount())
        + " · hạn "
        + TIME.format(b.getDueAt())
        + " · trưởng phòng: "
        + directory.name(directory.representativeOf(b.roomId()))
        + ".";
  }

  /** Ghi audit sau khi commit. Webhook ngân hàng (không đăng nhập) ghi với người thực hiện null. */
  public void audit(String action, String id, Object after) {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    audit.recordSuccessAfterCommit(
        "Điện nước",
        action,
        action,
        "ROOM_UTILITY",
        id,
        id,
        null,
        after,
        auth == null || auth instanceof AnonymousAuthenticationToken
            ? null
            : current.requireCurrentUser(),
        Map.of());
  }
}
