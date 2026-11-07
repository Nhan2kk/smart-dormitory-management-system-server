package fit.se.smartdormitorymanagementsystemserver.enums;

/**
 * Trạng thái hiển thị của một hóa đơn điện nước phòng, suy ra từ cột status và thời điểm thanh toán
 * (xem RoomUtilityBill#computeStage).
 */
public enum RoomUtilityBillStage {
  /** Chưa thanh toán, chưa hết thời gian được đóng trễ. */
  UNPAID,
  /** Hết thời gian được đóng trễ mà chưa thanh toán. */
  OVERDUE,
  /** Đã thanh toán trước khi hết thời gian được đóng trễ. */
  PAID,
  /** Thanh toán sau khi đã quá hạn. */
  PAID_LATE
}
