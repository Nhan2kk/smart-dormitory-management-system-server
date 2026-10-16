package fit.se.smartdormitorymanagementsystemserver.enums;

/** Loại báo cáo tách trách nhiệm, tự xác định theo người bị báo. */
public enum UtilityReportType {
  /** Người bị báo là trưởng phòng: đã thu tiền nhưng không đóng. */
  REPRESENTATIVE_COLLECTED,
  /** Người bị báo là thành viên: không góp phần tiền của mình. */
  MEMBER_NOT_CONTRIBUTED
}
