package fit.se.smartdormitorymanagementsystemserver.dto.notification;

import java.time.Instant;

/**
 * Một người nhận của thông báo chung.
 *
 * @param code mã sinh viên với sinh viên, tên đăng nhập với nhân viên
 * @param delivered {@code true} khi thông báo đã được gửi tới người này; {@code false} với thông báo
 *     nháp / đang hẹn giờ (danh sách là người sẽ nhận theo phạm vi đã chọn)
 */
public record AnnouncementRecipientResponse(
        String userId,
        String code,
        String fullName,
        String role,
        boolean delivered,
        Instant readAt,
        Instant acknowledgedAt) {
}
