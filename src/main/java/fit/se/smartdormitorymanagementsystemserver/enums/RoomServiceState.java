package fit.se.smartdormitorymanagementsystemserver.enums;

/**
 * Trạng thái dịch vụ điện nước của phòng gắn với một hóa đơn. Hệ thống không điều khiển thiết bị:
 * BQL thao tác ngoài thực tế rồi bấm xác nhận trên hệ thống.
 */
public enum RoomServiceState {
  /** Bình thường. */
  NORMAL,
  /** Hệ thống đề nghị tạm ngưng (đã hết ân hạn mà phòng vẫn chưa đóng). */
  SUSPENSION_PROPOSED,
  /** BQL đã tạm ngưng điện nước ngoài thực tế và đã xác nhận. */
  SUSPENDED,
  /** Phòng đã đóng đủ tiền, BQL cần khôi phục điện nước rồi xác nhận. */
  RESTORE_REQUIRED
}
