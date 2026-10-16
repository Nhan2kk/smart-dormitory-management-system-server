package fit.se.smartdormitorymanagementsystemserver.enums;

/** Các mốc thời gian của một hóa đơn điện nước phòng, theo thứ tự xảy ra. */
public enum BillMilestoneKey {
  /** Bắt đầu nhắc sắp hết hạn. */
  DUE_SOON,
  /** Hạn đóng. */
  DUE,
  /** Cảnh báo cuối trước khi hết ân hạn. */
  FINAL_WARNING,
  /** Hết ân hạn: ghi lỗi vi phạm và đề nghị tạm ngưng dịch vụ. */
  GRACE_END,
  /** Đề nghị kỷ luật vì quá hạn quá lâu. */
  DISCIPLINE
}
