package fit.se.smartdormitorymanagementsystemserver.service.webpush;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Cấu hình thông báo đẩy trên web ({@code app.web-push.*}). Thiếu cặp khóa VAPID thì tắt tính năng:
 * ứng dụng vẫn chạy, API khóa công khai trả {@code enabled=false}.
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.web-push")
public class WebPushProperties {
    /** Khóa công khai VAPID: điểm P-256 dạng không nén 65 byte, base64url. */
    private String publicKey;
    /** Khóa bí mật VAPID: số d 32 byte, base64url. */
    private String privateKey;
    /** Liên hệ của máy chủ gửi (mailto: hoặc https:), dịch vụ đẩy dùng khi cần báo lỗi. */
    private String subject = "https://sdms-server.duckdns.org";
    /** Thời gian dịch vụ đẩy giữ thông báo khi máy đang tắt (giây). */
    private int ttlSeconds = 24 * 60 * 60;

    /** Đủ cặp khóa để bật tính năng. */
    public boolean isConfigured() {
        return publicKey != null && !publicKey.isBlank() && privateKey != null && !privateKey.isBlank();
    }
}
