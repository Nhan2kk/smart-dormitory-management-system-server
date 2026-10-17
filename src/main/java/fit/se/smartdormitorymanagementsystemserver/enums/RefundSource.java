package fit.se.smartdormitorymanagementsystemserver.enums;

/** Nghiệp vụ làm phát sinh khoản hoàn tiền cho sinh viên. */
public enum RefundSource {
  /** Trả phòng: hoàn tiền cọc và tiền thuê đã đóng nhưng chưa ở hết (sau khi cấn trừ nợ). */
  ROOM_CHECKOUT,
  /** Chuyển phòng sang phòng rẻ hơn: hoàn tiền chênh lệch. */
  ROOM_TRANSFER
}
