package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityAccountEvent;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.util.Collection;
import java.util.LinkedHashSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Đẩy thay đổi trưởng phòng qua WebSocket cho các thành viên phòng sau khi giao dịch đã commit, để màn
 * hình điện nước đang mở tự cập nhật (hết trạng thái "chờ chấp nhận" ngay khi người nhận đồng ý).
 */
@Component
public class RoomUtilityRealtimePublisher {
  public static final String DESTINATION = "/queue/room-utility-accounts";
  private static final Logger log = LoggerFactory.getLogger(RoomUtilityRealtimePublisher.class);

  private final SimpMessagingTemplate messaging;
  private final UserRepository users;
  private final RoomUtilityDirectory directory;

  public RoomUtilityRealtimePublisher(
      SimpMessagingTemplate messaging, UserRepository users, RoomUtilityDirectory directory) {
    this.messaging = messaging;
    this.users = users;
    this.directory = directory;
  }

  /**
   * Báo cho thành viên đang ở phòng và những người liên quan (ví dụ trưởng phòng cũ) rằng tài khoản điện
   * nước của phòng vừa đổi.
   */
  public void publish(RoomUtilityAccountEvent event, Collection<String> extraRecipients) {
    var recipients = new LinkedHashSet<>(directory.members(event.roomId()));
    if (extraRecipients != null) extraRecipients.stream().filter(id -> id != null).forEach(recipients::add);
    afterCommit(() -> recipients.forEach(id -> send(id, event)));
  }

  private void send(String userId, RoomUtilityAccountEvent event) {
    try {
      users
          .findById(userId)
          .ifPresent(user -> messaging.convertAndSendToUser(user.getUsername(), DESTINATION, event));
    } catch (Exception error) {
      log.error("Cannot publish room utility account event to {}", userId, error);
    }
  }

  /** Chạy sau khi commit; không có giao dịch thì chạy ngay. */
  private void afterCommit(Runnable task) {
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
}
