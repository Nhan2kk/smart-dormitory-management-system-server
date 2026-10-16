package fit.se.smartdormitorymanagementsystemserver.enums;

/** Lý do ghi lỗi vi phạm nội quy tài chính (chậm đóng điện nước). */
public enum ViolationReason {
  /** Cả phòng không đóng đúng hạn. */
  ROOM_UNPAID,
  /** Trưởng phòng đã thu tiền của thành viên nhưng không đóng. */
  REPRESENTATIVE_COLLECTED,
  /** Thành viên không góp phần tiền của mình. */
  MEMBER_NOT_CONTRIBUTED
}
