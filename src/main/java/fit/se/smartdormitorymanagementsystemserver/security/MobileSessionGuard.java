package fit.se.smartdormitorymanagementsystemserver.security;

import fit.se.smartdormitorymanagementsystemserver.models.User;
import java.util.Objects;

/**
 * Mỗi tài khoản chỉ giữ một phiên mobile: đăng nhập mobile ở máy mới thay {@code users.mobile_session_id}, mọi
 * token mang id phiên cũ bị từ chối với mã {@link #CODE}.
 */
public final class MobileSessionGuard {
    /** Mã lỗi trả cho máy bị đăng nhập đè. */
    public static final String CODE = "SESSION_REPLACED";
    /** Thông báo hiển thị trên máy bị đăng nhập đè. */
    public static final String MESSAGE =
            "Tài khoản của bạn vừa đăng nhập trên một thiết bị khác. Vui lòng đăng nhập lại.";
    /** Thuộc tính request đánh dấu token bị từ chối vì phiên đã bị thay. */
    public static final String REQUEST_ATTRIBUTE = "sdms.auth.sessionReplaced";

    private MobileSessionGuard() {}

    /**
     * Phiên {@code sessionId} đã bị máy khác thay. Token web ({@code mobile = false}) luôn qua; tài khoản chưa từng
     * đăng nhập theo cơ chế này (id phiên null) cũng qua để không đẩy máy đang dùng bản cũ ra.
     */
    public static boolean isReplaced(User user, boolean mobile, String sessionId) {
        return mobile && user.getMobileSessionId() != null && !Objects.equals(user.getMobileSessionId(), sessionId);
    }
}
