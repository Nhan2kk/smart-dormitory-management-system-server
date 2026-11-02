package fit.se.smartdormitorymanagementsystemserver.service.payment;

import fit.se.smartdormitorymanagementsystemserver.dto.payment.BillPaymentEvent;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.RegistrationPaymentEvent;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.RoomUtilityPaymentEvent;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.util.Collection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Đẩy sự kiện thanh toán realtime (WebSocket) cho sinh viên sau khi giao dịch DB đã commit. */
@Component
public class RegistrationPaymentPublisher {
    private static final Logger log = LoggerFactory.getLogger(RegistrationPaymentPublisher.class);
    private final SimpMessagingTemplate messaging;
    private final UserRepository users;
    /** Tạo bộ phát sự kiện dùng STOMP và kho tài khoản. */
    public RegistrationPaymentPublisher(SimpMessagingTemplate messaging, UserRepository users) {
        this.messaging = messaging;
        this.users = users;
    }
    /** Báo thay đổi thanh toán lệ phí đăng ký. */
    public void publish(String studentId, RegistrationPaymentEvent event) {
        sendAfterCommit(studentId, "/queue/registration-payments", event);
    }

    /** Báo thay đổi thanh toán hóa đơn. */
    public void publishBill(String studentId, BillPaymentEvent event) {
        sendAfterCommit(studentId, "/queue/bill-payments", event);
    }

    /** Báo hóa đơn điện nước phòng đã thanh toán cho từng thành viên (ai đang mở QR cũng thấy ngay). */
    public void publishRoomUtility(Collection<String> studentIds, RoomUtilityPaymentEvent event) {
        studentIds.forEach(studentId -> sendAfterCommit(studentId, "/queue/room-utility-payments", event));
    }

    /** Gửi tới hàng đợi riêng của sinh viên sau khi commit (gửi ngay nếu không có giao dịch). */
    private void sendAfterCommit(String studentId, String destination, Object event) {
        Runnable send = () -> {
            try {
                users.findById(studentId).ifPresent(user ->
                        messaging.convertAndSendToUser(user.getUsername(), destination, event));
            } catch (Exception error) { log.error("Cannot publish payment event to {}", destination, error); }
        };
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else send.run();
    }
}
