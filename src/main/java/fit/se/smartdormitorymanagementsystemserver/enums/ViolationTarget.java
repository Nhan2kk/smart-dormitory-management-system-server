package fit.se.smartdormitorymanagementsystemserver.enums;

/** Đối tượng bị ghi lỗi của một hóa đơn. */
public enum ViolationTarget {
  /** Toàn bộ thành viên của kỳ hóa đơn (không có báo cáo nào được chấp nhận). */
  ROOM,
  /** Chỉ những người bị báo cáo và được BQL chấp nhận. */
  REPORTED_MEMBERS
}
