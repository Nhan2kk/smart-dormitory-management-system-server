package fit.se.smartdormitorymanagementsystemserver.dto.notification;

/**
 * Một lựa chọn trong bộ chọn người nhận: người dùng, tòa, tầng hoặc phòng.
 *
 * @param detail thông tin phụ (mã sinh viên · phòng, tòa của tầng, tòa · tầng của phòng)
 * @param residentCount số sinh viên đang ở (tòa / tầng / phòng); {@code null} với người dùng
 */
public record NotificationTargetOption(String id, String label, String detail, Long residentCount) {
}
