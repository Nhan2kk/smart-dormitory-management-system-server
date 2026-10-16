package fit.se.smartdormitorymanagementsystemserver.enums;

/**
 * Giai đoạn xử lý của một hóa đơn điện nước phòng. Thứ tự khai báo chính là thứ tự tiến triển: giai
 * đoạn chỉ tiến lên, không lùi. Giai đoạn được suy ra từ các mốc đã xảy ra trên hóa đơn (xem
 * RoomUtilityBill#refreshStage), nên luôn khớp với dữ liệu.
 */
public enum RoomUtilityBillStage {
  /** Trong hạn: vừa phát hành, chưa tới lúc nhắc. */
  IN_TERM,
  /** Sắp hết hạn: đã gửi nhắc trước hạn. */
  DUE_SOON,
  /** Đã quá hạn nhưng còn trong ân hạn: mọi thành viên được đóng thay, mở nhận báo cáo. */
  OVERDUE_IN_GRACE,
  /** Cảnh báo cuối: sắp hết ân hạn, sắp ghi lỗi. */
  GRACE_FINAL_WARNING,
  /** Đã hết ân hạn nhưng còn báo cáo chưa được BQL xét: tạm hoãn ghi lỗi. */
  VIOLATION_PENDING_REVIEW,
  /** Đã ghi lỗi vi phạm vào hồ sơ sinh viên. */
  VIOLATION_RECORDED,
  /** Quá hạn quá lâu: đã đề nghị BQL xử lý kỷ luật. */
  DISCIPLINE_PROPOSED,
  /** Đã thanh toán: dừng mọi bước xử lý. */
  PAID
}
