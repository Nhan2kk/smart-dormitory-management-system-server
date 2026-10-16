package fit.se.smartdormitorymanagementsystemserver.enums;

/** Lý do hệ thống đề nghị BQL xử lý kỷ luật. */
public enum DisciplineReason {
  /** Hóa đơn của phòng quá hạn quá số ngày cấu hình. Gắn với phòng. */
  OVERDUE_TOO_LONG,
  /** Sinh viên có đủ số lỗi còn hiệu lực trong khoảng thời gian cấu hình. Gắn với sinh viên. */
  REPEATED_VIOLATIONS
}
