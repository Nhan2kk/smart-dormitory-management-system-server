package fit.se.smartdormitorymanagementsystemserver.dto.roomutility;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class RoomUtilityDtos {
  private RoomUtilityDtos() {}

  public record PaymentStatus(
      String billStatus, String attemptStatus, Instant qrExpiresAt, Instant serverTime) {}

  public record Id(@NotBlank String id) {}

  public record RoomId(@NotBlank String roomId) {}

  public record Assignment(
      @NotBlank String roomId,
      @NotBlank String studentId,
      boolean confirmReplacement,
      String expectedRepresentativeId) {
    public Assignment(String roomId, String studentId) {
      this(roomId, studentId, false, null);
    }
  }

  public record Confirmation(@NotBlank String roomId, @NotBlank String note) {}

  /**
   * Cấu hình kỳ thanh toán. Ngưỡng cảnh báo bỏ trống thì lấy mặc định: cảnh báo mức 1 trước hạn 72 giờ,
   * mức 2 khi quá hạn 2 ngày, ghi lỗi khi quá hạn 4 ngày, mức 3 khi quá hạn 15 ngày hoặc 3 kỳ quá hạn
   * trong 12 tháng.
   */
  public record ScheduleInput(
      @Min(1) @Max(28) int closeDay,
      @Min(0) @Max(23) int closeHour,
      @Min(1) @Max(60) int paymentDays,
      @Min(0) @Max(23) int dueHour,
      boolean automaticIssue,
      @NotNull Instant effectiveFrom,
      @Min(1) @Max(1440) Integer warningHours,
      @Min(1) @Max(60) Integer level2OverdueDays,
      @Min(1) @Max(90) Integer violationOverdueDays,
      @Min(1) @Max(180) Integer level3OverdueDays,
      @Min(1) @Max(12) Integer level3OverdueCount) {}

  public record Schedule(
      String id,
      int closeDay,
      int closeHour,
      int paymentDays,
      int dueHour,
      boolean automaticIssue,
      Instant effectiveFrom,
      int warningHours,
      int level2OverdueDays,
      int violationOverdueDays,
      int level3OverdueDays,
      int level3OverdueCount) {}

  /** Thành viên báo trưởng phòng đã thu tiền nhưng chưa đóng. */
  public record ReportInput(
      @NotBlank String billId, @NotBlank @Size(min = 10, max = 1000) String content) {}

  public record Report(
      String id,
      String billId,
      String reporterId,
      String reporterName,
      String representativeId,
      String representativeName,
      String content,
      Instant createdAt) {}

  public record Violation(
      String id,
      String billId,
      String roomId,
      String roomCode,
      String studentId,
      String studentName,
      String studentCode,
      String reason,
      BigDecimal amount,
      int overdueDays,
      Instant createdAt) {}

  public record ViolationSearch(String roomId) {}

  /** BQL thu tiền mặt tại văn phòng; bắt buộc có số biên lai và ít nhất 1 chứng từ. */
  public record CashPayment(
      @NotBlank String billId,
      @NotBlank @Size(max = 60) String receiptNo,
      String collectedFrom,
      @Size(max = 1000) String note,
      @NotEmpty @Size(max = 5) List<@NotBlank String> attachmentIds) {}

  public record Member(String id, String name) {}

  public record Account(
      String roomId,
      String roomCode,
      String representativeId,
      String representativeName,
      String proposedRepresentativeId,
      List<Member> members,
      Instant lastClosedAt,
      Instant debtConfirmedAt,
      String debtResolution) {}

  public record Initialize(@NotBlank String roomId, @NotNull Instant from) {}

  public record Issue(@NotBlank String roomId, @NotNull Instant to, boolean finalSettlement) {}

  public record Search(String roomId, boolean debtOnly) {}

  public record Bill(
      String id,
      String roomId,
      String roomCode,
      Instant periodFrom,
      Instant periodTo,
      Instant dueAt,
      String representativeId,
      String representativeName,
      BigDecimal electricityKwh,
      BigDecimal waterM3,
      BigDecimal amount,
      String status,
      Instant paidAt,
      boolean canPay,
      String pricingSnapshot,
      boolean finalSettlement,
      int warningLevel,
      long overdueDays,
      Instant level1WarnedAt,
      Instant level2WarnedAt,
      Instant violationRecordedAt,
      String violationTarget,
      Instant level3FlaggedAt,
      Instant violationAt,
      boolean canReport,
      boolean reported,
      int reportCount,
      String paymentMethod,
      String paidBy,
      String paidByName,
      String cashReceiptNo,
      String cashNote,
      List<fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse>
          cashProofs) {}

  public record Preview(
      Account account,
      Instant from,
      Instant to,
      Instant dueAt,
      BigDecimal electricityKwh,
      BigDecimal waterM3,
      BigDecimal amount,
      String pricingSnapshot) {}

  public record Handover(
      String id,
      String previousRepresentativeId,
      String representativeId,
      String actorId,
      String action,
      Instant createdAt) {}
}
