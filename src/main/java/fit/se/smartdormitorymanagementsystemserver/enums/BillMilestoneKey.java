package fit.se.smartdormitorymanagementsystemserver.enums;

/** Các mốc thời gian của một hóa đơn điện nước phòng, theo thứ tự xảy ra. */
public enum BillMilestoneKey {
  /** Nhắc sắp tới hạn thanh toán. */
  DUE_SOON,
  /** Ngày thanh toán. */
  DUE,
  /** Hết thời gian được đóng trễ: chưa đóng thì hóa đơn quá hạn. */
  LATE_END
}
