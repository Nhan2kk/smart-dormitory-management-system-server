package fit.se.smartdormitorymanagementsystemserver.dto.roomutility;

import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Các DTO của nghiệp vụ điện nước theo phòng. */
public final class RoomUtilityDtos {
  /** Lớp gom DTO, không tạo đối tượng. */
  private RoomUtilityDtos() {}

  /** Trạng thái thanh toán hóa đơn điện nước. */
  public record PaymentStatus(
      String billStatus, String attemptStatus, Instant qrExpiresAt, Instant serverTime) {}

  /** Id hóa đơn/đối tượng điện nước. */
  public record Id(@NotBlank String id) {}

  /** Id phòng. */
  public record RoomId(@NotBlank String roomId) {}

  /** Chỉ định/đề nghị trưởng phòng (phòng, sinh viên). */
  public record Assignment(
      @NotBlank String roomId,
      @NotBlank String studentId,
      Boolean confirmReplacement,
      String expectedRepresentativeId) {
    /** Jackson 3 không cho null vào kiểu boolean: FE không gửi trường này thì coi là false. */
    public Assignment {
      confirmReplacement = Boolean.TRUE.equals(confirmReplacement);
    }

    /** Chỉ định không kèm ghi chú. */
    public Assignment(String roomId, String studentId) {
      this(roomId, studentId, false, null);
    }
  }

  /** Xác nhận công nợ điện nước của phòng kèm ghi chú. */
  public record Confirmation(@NotBlank String roomId, @NotBlank String note) {}

  // ── Cấu hình lịch chốt và các mốc xử lý ─────────────────────────────────────────────

  /**
   * Cấu hình lịch chốt, hạn đóng và các mốc xử lý khi chậm đóng. Tất cả trường đều bắt buộc. Xem ý
   * nghĩa từng trường ở RoomUtilitySchedule.
   */
  public record ScheduleInput(
      @Min(1) @Max(31) int closeDay,
      @Min(0) @Max(23) int closeHour,
      /** Hạn đóng = ngày chốt + chừng này ngày; tối đa 28 để hạn luôn trước lần chốt kế tiếp. */
      @Min(1) @Max(28) int paymentDays,
      @Min(0) @Max(23) int dueHour,
      @Min(0) @Max(59) int dueMinute,
      @Min(1) @Max(720) int dueSoonWarningHours,
      @Min(0) @Max(23) int dailyReminderHour,
      @Min(1) @Max(30) int gracePeriodDays,
      @Min(1) @Max(720) int finalWarningHoursBeforeGraceEnd,
      boolean suspensionEnabled,
      @Min(2) @Max(180) int disciplineOverdueDays,
      @Min(2) @Max(12) int disciplineViolationCount,
      @Min(1) @Max(24) int disciplineWindowMonths,
      boolean automaticIssue,
      /** Bắt buộc khi lưu; có thể trống khi chỉ xem trước. */
      Instant effectiveFrom) {}

  /** Xem trước các mốc của cấu hình cho một tháng mẫu (yyyy-MM, trống = tháng hiện tại). */
  public record SchedulePreviewInput(
      @NotNull @Valid ScheduleInput schedule,
      @Pattern(regexp = "^$|^\\d{4}-(0[1-9]|1[0-2])$") String month) {}

  /** Lịch chốt điện nước (ngày/giờ chốt, hạn đóng, ân hạn, tự phát hành). */
  public record Schedule(
      String id,
      int closeDay,
      int closeHour,
      /** Chỉ có ở phiên bản lưu theo kiểu "ngày X trong tháng"; null = hạn = ngày chốt + paymentDays. */
      Integer dueDayOfMonth,
      int dueHour,
      int dueMinute,
      int paymentDays,
      int dueSoonWarningHours,
      int dailyReminderHour,
      int gracePeriodDays,
      int finalWarningHoursBeforeGraceEnd,
      boolean suspensionEnabled,
      int disciplineOverdueDays,
      int disciplineViolationCount,
      int disciplineWindowMonths,
      boolean automaticIssue,
      Instant effectiveFrom,
      Instant createdAt) {}

  /** Các mốc của một tháng mẫu theo cấu hình. */
  public record SchedulePreview(
      String month,
      Instant closeAt,
      Instant dueSoonAt,
      Instant dueAt,
      Instant firstDailyReminderAt,
      Instant finalWarningAt,
      Instant graceEndsAt,
      Instant disciplineAt,
      /** Số ngày từ lúc chốt tới hạn đóng. */
      int paymentDays) {}

  /** Quy định đang áp dụng (cho sinh viên) và các mốc của kỳ gần nhất làm ví dụ. */
  public record PolicyView(Schedule schedule, SchedulePreview example) {}

  // ── Báo cáo tách trách nhiệm ────────────────────────────────────────────────────────

  /** Thành viên báo một người trong phòng (trưởng phòng hoặc thành viên khác). */
  public record ReportInput(
      @NotBlank String billId,
      @NotBlank String accusedStudentId,
      @NotBlank @Size(min = 10, max = 1000) String content) {}

  /** BQL xét báo cáo: decision chỉ nhận ACCEPTED hoặc REJECTED. */
  public record ReportReview(
      @NotBlank String id,
      @NotNull UtilityReportStatus decision,
      @NotBlank @Size(min = 5, max = 1000) String note) {}

  /** Phản ánh của thành viên về việc đóng tiền điện nước. */
  public record Report(
      String id,
      String billId,
      String roomId,
      String roomCode,
      UtilityReportType type,
      UtilityReportStatus status,
      /** Null khi người xem là người bị báo (giấu tên người báo). */
      String reporterId,
      String reporterName,
      String accusedStudentId,
      String accusedName,
      String content,
      Instant createdAt,
      Instant reviewedAt,
      String reviewedByName,
      String reviewNote,
      /** Hạn cuối gửi/xét trước khi ghi lỗi (= hết ân hạn). */
      Instant reportDeadline,
      /** Người xem là người gửi. */
      boolean mine,
      /** Người xem là người bị báo. */
      boolean aboutMe) {}

  // ── Lỗi vi phạm ─────────────────────────────────────────────────────────────────────

  /** Một lỗi vi phạm đóng tiền điện nước. */
  public record Violation(
      String id,
      String billId,
      String roomId,
      String roomCode,
      String studentId,
      String studentName,
      String studentCode,
      ViolationReason reason,
      ViolationStatus status,
      BigDecimal amount,
      int overdueDays,
      Instant createdAt,
      Instant revokedAt,
      String revokedByName,
      String revokeReason) {}

  /** Bộ lọc vi phạm theo phòng. */
  public record ViolationSearch(String roomId) {}

  /** Thu hồi một lỗi vi phạm kèm lý do. */
  public record ViolationRevoke(@NotBlank String id, @NotBlank @Size(min = 10, max = 1000) String reason) {}

  // ── Tạm ngưng dịch vụ ───────────────────────────────────────────────────────────────

  /** BQL xác nhận một thao tác dịch vụ (tạm ngưng / không tạm ngưng / khôi phục). */
  public record ServiceAction(@NotBlank String billId, @NotBlank @Size(min = 5, max = 1000) String note) {}

  // ── Đề nghị kỷ luật ─────────────────────────────────────────────────────────────────

  /** Bộ lọc đề xuất kỷ luật theo trạng thái. */
  public record DisciplineSearch(DisciplineStatus status) {}

  /** Ghi nhận đã xử lý một đề xuất kỷ luật. */
  public record DisciplineHandle(@NotBlank String id, @NotBlank @Size(min = 5, max = 1000) String note) {}

  /** Một đề xuất kỷ luật điện nước. */
  public record Discipline(
      String id,
      String billId,
      String roomId,
      String roomCode,
      /** Null nếu đề nghị theo phòng. */
      String studentId,
      String studentName,
      String studentCode,
      DisciplineReason reason,
      Integer violationCount,
      DisciplineStatus status,
      Instant createdAt,
      Instant handledAt,
      String handledByName,
      String handledNote) {}

  // ── Thu tiền mặt ────────────────────────────────────────────────────────────────────

  /** BQL thu tiền mặt tại văn phòng; bắt buộc có số biên lai và ít nhất 1 chứng từ. */
  public record CashPayment(
      @NotBlank String billId,
      @NotBlank @Size(max = 60) String receiptNo,
      String collectedFrom,
      @Size(max = 1000) String note,
      @NotEmpty @Size(max = 5) List<@NotBlank String> attachmentIds) {}

  // ── Phòng và hóa đơn ────────────────────────────────────────────────────────────────

  /** Một thành viên của phòng. */
  public record Member(String id, String name) {}

  /** Tài khoản điện nước của phòng: trưởng phòng, thành viên, mốc chốt, công nợ. */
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

  /** Khởi tạo mốc đầu kỳ điện nước cho phòng. */
  public record Initialize(@NotBlank String roomId, @NotNull Instant from) {}

  /** Khởi tạo mốc đầu kỳ cho nhiều phòng một lần. */
  public record InitializeMany(@NotEmpty List<@Valid Initialize> rooms) {}

  /**
   * Trạng thái chốt của một phòng. {@code issue} là mã lý do (ROOM_UTILITY_READY khi sẵn sàng),
   * {@code message} là câu mô tả tiếng Việt; {@code suggestedStart} chỉ có khi phòng chưa có mốc mà đã
   * có sinh viên nhận phòng; {@code nextCutoff} là kỳ chốt kế tiếp tính từ mốc đầu kỳ.
   */
  public record ClosingStatus(
      String roomId,
      String roomCode,
      int memberCount,
      int checkedInCount,
      String representativeId,
      String representativeName,
      Instant lastClosedAt,
      Instant suggestedStart,
      Instant nextCutoff,
      String issue,
      String message) {}

  /** Chốt/phát hành hóa đơn tới mốc (có thể là quyết toán cuối). */
  public record Issue(@NotBlank String roomId, @NotNull Instant to, boolean finalSettlement) {}

  /**
   * Tìm hóa đơn. Các bộ lọc mới đều có thể bỏ trống.
   *
   * @param debtOnly chỉ hóa đơn chưa trả đã qua hạn
   * @param stages chỉ các giai đoạn này
   * @param serviceStates chỉ các trạng thái dịch vụ này
   * @param pendingReportsOnly chỉ hóa đơn còn báo cáo chờ xét
   */
  public record Search(
      String roomId,
      boolean debtOnly,
      List<RoomUtilityBillStage> stages,
      List<RoomServiceState> serviceStates,
      Boolean pendingReportsOnly) {
    /** Bộ lọc theo phòng và chỉ lấy nợ quá hạn. */
    public Search(String roomId, boolean debtOnly) {
      this(roomId, debtOnly, null, null, null);
    }
  }

  /** Một mốc thời gian của hóa đơn; reached = đã tới mốc (theo giờ máy chủ). */
  public record Milestone(BillMilestoneKey key, Instant at, boolean reached) {}

  /** Sinh viên đã bị ghi lỗi trong hóa đơn. */
  public record ViolatedStudent(
      String id, String name, ViolationReason reason, ViolationStatus status) {}

  /** Hóa đơn điện nước kèm giai đoạn, người phải đóng và phản ánh. */
  public record Bill(
      String id,
      String roomId,
      String roomCode,
      Instant periodFrom,
      Instant periodTo,
      Instant issuedAt,
      Instant dueAt,
      String representativeId,
      String representativeName,
      BigDecimal electricityKwh,
      BigDecimal waterM3,
      BigDecimal amount,
      /** PENDING | OVERDUE | PAID. */
      String status,
      Instant paidAt,
      String pricingSnapshot,
      boolean finalSettlement,
      // Giai đoạn và mốc thời gian
      RoomUtilityBillStage stage,
      List<Milestone> milestones,
      /** Mốc sắp tới gần nhất (null nếu đã đóng hoặc đã qua mọi mốc). */
      Milestone nextMilestone,
      long overdueDays,
      // Chia tiền tham khảo và quyền thanh toán
      int memberCount,
      /** Số tiền mỗi người (tham khảo, làm tròn lên 1.000 ₫). */
      BigDecimal sharePerMember,
      RoomUtilityPayer payableBy,
      boolean canPay,
      // Báo cáo
      boolean canReport,
      Instant reportDeadline,
      List<Member> reportableMembers,
      /** Báo cáo của người xem cho hóa đơn này (null nếu chưa gửi). */
      Report myReport,
      /** Người xem đang bị báo trong một báo cáo chưa bị bác bỏ. */
      boolean reportedAgainstMe,
      int reportCount,
      int pendingReportCount,
      // Lỗi vi phạm
      ViolationTarget violationTarget,
      Instant violationRecordedAt,
      Instant violationReviewHeldAt,
      List<ViolatedStudent> violatedStudents,
      // Dịch vụ
      /** Cấu hình của kỳ có đề nghị tạm ngưng khi hết ân hạn hay không. */
      boolean suspensionEnabled,
      RoomServiceState serviceState,
      Instant suspensionProposedAt,
      Instant serviceSuspendedAt,
      Instant restoreRequestedAt,
      Instant serviceRestoredAt,
      String serviceNote,
      // Kỷ luật
      Instant disciplineProposedAt,
      // Thanh toán
      String paymentMethod,
      String paidBy,
      String paidByName,
      String cashReceiptNo,
      String cashNote,
      List<AttachmentSummaryResponse> cashProofs) {}

  /** Xem trước hóa đơn điện nước tới mốc chốt. */
  public record Preview(
      Account account,
      Instant from,
      Instant to,
      Instant dueAt,
      BigDecimal electricityKwh,
      BigDecimal waterM3,
      BigDecimal amount,
      String pricingSnapshot) {}

  /** Một lần bàn giao trưởng phòng. */
  public record Handover(
      String id,
      String previousRepresentativeId,
      String representativeId,
      String actorId,
      String action,
      Instant createdAt) {}
}
