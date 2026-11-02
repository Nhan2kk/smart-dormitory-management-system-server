package fit.se.smartdormitorymanagementsystemserver.dto.refund;

import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.RefundSource;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Các DTO của nhật ký hoàn tiền. */
public final class RefundLogDtos {
  /** Lớp gom DTO, không tạo đối tượng. */
  private RefundLogDtos() {}

  /**
   * Tìm nhật ký hoàn tiền. Các trường đều có thể bỏ trống.
   *
   * @param keyword mã hoàn tiền, MSSV, tên sinh viên, phòng, số tài khoản, người hoàn
   * @param source chỉ trả phòng hoặc chỉ chuyển phòng
   * @param fromDate từ ngày hoàn (giờ Việt Nam, tính cả ngày này)
   * @param toDate đến ngày hoàn (giờ Việt Nam, tính cả ngày này)
   */
  public record Search(String keyword, RefundSource source, LocalDate fromDate, LocalDate toDate) {}

  /** Id bản ghi hoàn tiền. */
  public record Id(@NotBlank String id) {}

  /** Một dòng nhật ký hoàn tiền. */
  public record Item(
      String id,
      String refundCode,
      RefundSource source,
      String requestId,
      String roomCode,
      String targetRoomCode,
      String studentId,
      String studentCode,
      String studentName,
      String accountHolder,
      String accountNumber,
      String bankName,
      String bankBranch,
      BigDecimal depositAmount,
      BigDecimal rentAmount,
      BigDecimal priceDifferenceAmount,
      BigDecimal debtOffsetAmount,
      BigDecimal amount,
      OffsetDateTime refundedAt,
      String refundedByUsername,
      String refundedByName,
      int proofCount,
      String note) {}

  /** Chi tiết: thêm danh sách tệp minh chứng có đường dẫn xem/tải. */
  public record Detail(Item item, List<AttachmentSummaryResponse> proofs) {}

  /** Kết quả tìm kiếm kèm tổng số lần hoàn và tổng tiền đã chi theo bộ lọc. */
  public record SearchResult(List<Item> items, int count, BigDecimal totalAmount) {}
}
