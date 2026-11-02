package fit.se.smartdormitorymanagementsystemserver.service.report;

import fit.se.smartdormitorymanagementsystemserver.enums.PaymentLedgerStatus;
import java.time.Instant;

/**
 * Một khoản thu đã chuẩn hoá cho thống kê doanh thu và công nợ: phí đăng ký KTX, hoá đơn phát sinh
 * hoặc hoá đơn điện nước phòng.
 *
 * @param category room | utilities | services | penalties
 * @param dueSoonAt mốc bắt đầu nhắc sắp tới hạn; null khi nguồn không có mốc riêng
 */
public record ReportCharge(
    String id,
    String category,
    String studentCode,
    String studentName,
    String building,
    String room,
    long amount,
    Instant issuedAt,
    Instant dueAt,
    Instant dueSoonAt,
    PaymentLedgerStatus status,
    Instant paidAt) {

  /** Khoản đã thu. */
  public boolean paid() {
    return status == PaymentLedgerStatus.PAID;
  }
}
