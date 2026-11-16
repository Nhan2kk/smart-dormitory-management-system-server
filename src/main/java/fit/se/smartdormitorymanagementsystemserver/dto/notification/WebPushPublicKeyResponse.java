package fit.se.smartdormitorymanagementsystemserver.dto.notification;

/** Khóa công khai VAPID cho trình duyệt đăng ký thông báo đẩy; {@code enabled=false} khi máy chủ chưa bật. */
public record WebPushPublicKeyResponse(boolean enabled, String publicKey) {
}
