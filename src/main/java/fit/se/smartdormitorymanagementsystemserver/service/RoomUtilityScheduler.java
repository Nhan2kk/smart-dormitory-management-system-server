package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityEscalationService;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Ba tác vụ định kỳ của điện nước phòng, chạy mỗi 60 giây trên scheduler riêng: xử lý giai đoạn và
 * nhắc nợ của hóa đơn chưa đóng, tự động chốt kỳ, gửi thông báo trong outbox. Lỗi của một hóa đơn
 * hoặc một phòng không dừng các mục còn lại.
 */
@Component
@RequiredArgsConstructor
public class RoomUtilityScheduler {
  private static final Logger LOG = LoggerFactory.getLogger(RoomUtilityScheduler.class);
  private final RoomUtilityService service;
  private final RoomRepository rooms;
  private final RoomUtilityBillRepository bills;
  private final RoomUtilityNotificationRepository outbox;
  private final RoomUtilityNotificationService delivery;
  private final RoomUtilityEscalationService escalation;

  @Scheduled(fixedDelay = 60000, initialDelay = 60000, scheduler = "roomUtilityTaskScheduler")
  public void scanReminders() {
    for (var bill : bills.findByStatusInOrderByDueAtAsc(java.util.List.of("PENDING", "OVERDUE"))) {
      try {
        escalation.advance(bill.getId(), Instant.now());
      } catch (Exception e) {
        LOG.warn("Room utility reminder {} failed: {}", bill.getId(), e.getMessage());
      }
    }
  }

  @Scheduled(fixedDelay = 60000, initialDelay = 60000, scheduler = "roomUtilityTaskScheduler")
  public void scanClosing() {
    for (var room : rooms.findAll()) {
      try {
        service.automaticIssue(room.getId());
      } catch (Exception e) {
        LOG.debug("Room utility close {} pending: {}", room.getId(), e.getMessage());
        try {
          service.issueFailed(room.getId(), e.getMessage());
        } catch (Exception failure) {
          LOG.warn("Cannot record room closing failure {}", room.getId());
        }
      }
    }
  }

  @Scheduled(fixedDelay = 60000, initialDelay = 60000, scheduler = "roomUtilityTaskScheduler")
  public void deliverNotifications() {
    for (var n : outbox.findTop100ByDeliveredAtIsNullOrderByCreatedAtAsc()) {
      try {
        delivery.deliver(n.getId());
      } catch (Exception e) {
        LOG.warn("Room utility notification {} pending retry", n.getId());
      }
    }
  }
}
