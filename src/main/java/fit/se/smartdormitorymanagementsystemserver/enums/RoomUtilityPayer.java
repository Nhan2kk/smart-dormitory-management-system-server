package fit.se.smartdormitorymanagementsystemserver.enums;

/** Ai được thanh toán hóa đơn phòng ở thời điểm hiện tại. */
public enum RoomUtilityPayer {
  /** Trước hạn: chỉ trưởng phòng (người đại diện). */
  REPRESENTATIVE_ONLY,
  /** Đã quá hạn: mọi thành viên đang ở phòng đều được đóng thay. */
  ALL_MEMBERS
}
