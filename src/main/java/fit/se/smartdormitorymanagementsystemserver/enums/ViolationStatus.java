package fit.se.smartdormitorymanagementsystemserver.enums;

/** Trạng thái của một lỗi vi phạm. */
public enum ViolationStatus {
  /** Còn hiệu lực, được tính khi xét tái phạm. */
  ACTIVE,
  /** BQL đã thu hồi (khiếu nại đúng, ghi nhầm), không tính tái phạm. */
  REVOKED
}
