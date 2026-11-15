package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Relational outbox commits with bills; Mongo delivery is retried using stable event IDs. */
@Service
@RequiredArgsConstructor
public class RoomUtilityNotificationService {
  private final RoomUtilityNotificationRepository outbox;
  private final RoomUtilityBillRepository bills;
  private final UserRepository users;
  private final NotifyService notifications;

  /**
   * Gửi ngay một thông báo vừa ghi vào outbox, trong giao dịch riêng (gọi sau khi giao dịch ghi đã
   * commit). Nếu lỗi, thông báo vẫn nằm trong outbox và RoomUtilityScheduler gửi lại ở lượt quét kế.
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void deliverNow(String id) {
    deliver(id);
  }

  /** Gửi một thông báo điện nước trong hàng đợi (khóa hóa đơn trước, bỏ qua nếu đã gửi hoặc đã thanh toán). */
  @Transactional
  public void deliver(String id) {
    var n = outbox.findLockedById(id).orElseThrow();
    if (n.getDeliveredAt() != null) return;
    // Lock the bill before sending a reminder so concurrent payment cannot commit between check and
    // send.
    if (n.isReminder()
        && n.billId() != null
        && bills
            .findLockedById(n.billId())
            .map(b -> "PAID".equals(b.getStatus()))
            .orElse(true)) {
      n.setDeliveredAt(Instant.now());
      return;
    }
    notifications.createSystemNotify(
        n.getId(),
        n.getTitle(),
        n.getContent(),
        NotifyKind.INFO,
        NotificationPriority.IMPORTANT,
        n.getTargetPath(),
        false,
        users.findByIdInAndActiveTrue(Arrays.asList(n.getRecipientIds().split(","))));
    n.setDeliveredAt(Instant.now());
  }
}
