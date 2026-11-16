package fit.se.smartdormitorymanagementsystemserver.models.notification;

import java.time.Instant;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Đăng ký nhận thông báo đẩy của một trình duyệt / ứng dụng web cài ra màn hình chính (collection
 * web_push_subscriptions). Mỗi endpoint chỉ thuộc một người: đăng nhập tài khoản khác trên cùng máy thì
 * chuyển sang người mới.
 */
@Data
@Document(collection = "web_push_subscriptions")
public class WebPushSubscription {
    /** SHA-256 của endpoint, để đăng ký lại cùng máy không tạo bản ghi trùng. */
    @Id
    private String id;
    @Indexed
    private String userId;
    private String endpoint;
    /** Khóa công khai P-256 của trình duyệt (base64url). */
    private String p256dh;
    /** Bí mật xác thực 16 byte của trình duyệt (base64url). */
    private String auth;
    private String userAgent;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant lastDeliveredAt;
}
