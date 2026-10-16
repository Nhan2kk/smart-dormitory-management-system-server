package fit.se.smartdormitorymanagementsystemserver.enums;

/** Trạng thái xét duyệt của một báo cáo tách trách nhiệm. */
public enum UtilityReportStatus {
  /** Chờ BQL xét. Còn báo cáo chờ xét thì hệ thống hoãn ghi lỗi. */
  PENDING,
  /** BQL chấp nhận: chỉ người bị báo bị ghi lỗi. */
  ACCEPTED,
  /** BQL bác bỏ: báo cáo không được tính. */
  REJECTED,
  /** Người gửi đã rút khi BQL chưa xét. */
  WITHDRAWN
}
