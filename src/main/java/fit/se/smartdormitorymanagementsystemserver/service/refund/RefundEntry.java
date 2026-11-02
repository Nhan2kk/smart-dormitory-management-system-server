package fit.se.smartdormitorymanagementsystemserver.service.refund;

import fit.se.smartdormitorymanagementsystemserver.enums.RefundSource;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutRequest;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferRequest;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Thông tin một lần hoàn tiền do nghiệp vụ trả phòng / chuyển phòng cung cấp, dùng để ghi nhật ký
 * hoàn tiền, audit và thông báo.
 *
 * @param amount số tiền KTX thực chuyển cho sinh viên
 * @param depositAmount tiền cọc được hoàn (trả phòng)
 * @param rentAmount tiền thuê đã đóng nhưng chưa ở hết (trả phòng)
 * @param priceDifferenceAmount tiền chênh lệch giá phòng (chuyển phòng)
 * @param debtOffsetAmount phần đã cấn trừ vào hóa đơn còn nợ, không chi ra
 * @param actor người BQL xác nhận đã hoàn
 */
public record RefundEntry(
    RefundSource source,
    String requestId,
    String studentId,
    String roomCode,
    String targetRoomCode,
    BigDecimal amount,
    BigDecimal depositAmount,
    BigDecimal rentAmount,
    BigDecimal priceDifferenceAmount,
    BigDecimal debtOffsetAmount,
    List<String> proofAttachmentIds,
    String note,
    User actor,
    OffsetDateTime refundedAt) {

  /** Hoàn tiền khi trả phòng: tiền cọc + tiền thuê chưa ở hết, trừ phần cấn nợ, còn lại chi ra. */
  public static RefundEntry forCheckout(
      RoomCheckoutRequest request,
      List<String> proofIds,
      String note,
      User actor,
      OffsetDateTime refundedAt) {
    return new RefundEntry(
        RefundSource.ROOM_CHECKOUT,
        request.getId(),
        request.studentId(),
        code(request.getRoom()),
        null,
        request.getRefundPayoutAmount(),
        request.getDepositRefundAmount(),
        request.getRentRefundAmount(),
        null,
        request.getDebtOffsetAmount(),
        proofIds,
        note,
        actor,
        refundedAt);
  }

  /** Hoàn tiền chênh lệch khi chuyển sang phòng rẻ hơn. */
  public static RefundEntry forTransfer(
      RoomTransferRequest request,
      BigDecimal amount,
      List<String> proofIds,
      String note,
      User actor,
      OffsetDateTime refundedAt) {
    return new RefundEntry(
        RefundSource.ROOM_TRANSFER,
        request.getId(),
        request.studentId(),
        code(request.getCurrentRoom()),
        code(request.getDesiredRoom()),
        amount,
        null,
        null,
        amount,
        null,
        proofIds,
        note,
        actor,
        refundedAt);
  }

  /** Mã phòng; null thì null. */
  private static String code(Room room) {
    return room == null ? null : room.getCode();
  }
}
