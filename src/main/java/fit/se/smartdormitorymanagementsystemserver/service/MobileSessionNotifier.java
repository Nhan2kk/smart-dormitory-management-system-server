package fit.se.smartdormitorymanagementsystemserver.service;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Báo qua WebSocket rằng tài khoản vừa đăng nhập mobile ở máy khác. Máy nhận tự gọi lại API: máy cũ bị từ chối
 * (SESSION_REPLACED) và về màn đăng nhập, máy mới vẫn dùng bình thường.
 */
@Service
public class MobileSessionNotifier {
    private static final Logger log = LoggerFactory.getLogger(MobileSessionNotifier.class);
    private static final String DESTINATION = "/queue/session";

    private final SimpMessagingTemplate messaging;

    /** Tạo bộ gửi tín hiệu phiên mobile. */
    public MobileSessionNotifier(SimpMessagingTemplate messaging) {
        this.messaging = messaging;
    }

    /** Gửi sau khi giao dịch đăng nhập đã lưu, để máy cũ kiểm tra lại thì thấy phiên mới. */
    public void sessionChanged(String username) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(username);
                }
            });
        } else {
            send(username);
        }
    }

    /** Đẩy tín hiệu tới mọi kết nối WebSocket của tài khoản; lỗi chỉ ghi log. */
    private void send(String username) {
        try {
            messaging.convertAndSendToUser(username, DESTINATION, Map.of("type", "SESSION_CHANGED"));
        } catch (RuntimeException exception) {
            log.warn("Không gửi được tín hiệu đổi phiên mobile cho {}", username, exception);
        }
    }
}
