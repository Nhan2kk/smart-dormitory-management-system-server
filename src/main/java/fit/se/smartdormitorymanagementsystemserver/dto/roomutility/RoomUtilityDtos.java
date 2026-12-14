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

  // ── Cấu hình lịch chốt và thanh toán ─────────────────────────────────────────────────

  /**
   * Cấu hình lịch chốt và thanh toán. Ngày chốt và ngày thanh toán giới hạn 1–28 để tháng nào cũng có.
   *
   * @param closeDay ngày chốt chỉ số, lúc 00:00
   * @param dueDay ngày thanh toán, lúc 23:59 (không sau ngày chốt thì thuộc tháng sau)
   * @param lateDays số ngày được đóng trễ sau ngày thanh toán, hết thì quá hạn
   * @param reminderDays nhắc trước ngày thanh toán bao nhiêu ngày
   * @param effectiveFrom bắt buộc khi lưu; có thể trống khi chỉ xem trước
   */
  public record ScheduleInput(
      @Min(1) @Max(28) int closeDay,
      @Min(1) @Max(28) int dueDay,
      @Min(0) @Max(15) int lateDays,
      @Min(1) @Max(10) int reminderDays,
      boolean automaticIssue,
      Instant effectiveFrom) {}

  /** Xem trước các mốc của cấu hình cho một tháng mẫu (yyyy-MM, trống = tháng hiện tại). */
  public record SchedulePreviewInput(
      @NotNull @Valid ScheduleInput schedule,
      @Pattern(regexp = "^$|^\\d{4}-(0[1-9]|1[0-2])$") String month) {}

  /** Một phiên bản lịch chốt và thanh toán. */
  public record Schedule(
      String id,
      int closeDay,
      int dueDay,
      int lateDays,
      int reminderDays,
      boolean automaticIssue,
      Instant effectiveFrom,
      Instant createdAt) {}

  /**
   * Các mốc của một tháng mẫu theo cấu hình.
   *
   * @param closeAt lúc chốt chỉ số
   * @param reminderAt lúc gửi nhắc trước hạn
   * @param dueAt hạn thanh toán
   * @param lateUntil hết thời gian được đóng trễ (sau mốc này chưa đóng là quá hạn)
   */
  public record SchedulePreview(
      String month, Instant closeAt, Instant reminderAt, Instant dueAt, Instant lateUntil) {}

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
      /** Người xem là người gửi. */
      boolean mine,
      /** Người xem là người bị báo. */
      boolean aboutMe) {}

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

  /** Hóa đơn điện nước phòng chưa đóng, rút gọn cho màn gửi yêu cầu chuyển/trả phòng. */
  public record UnpaidBill(
      String id,
      String roomCode,
      Instant periodFrom,
      Instant periodTo,
      Instant dueAt,
      BigDecimal amount) {}

  /**
   * Việc điện nước phải xử lý trước khi rời phòng.
   *
   * @param needsHandover đang là trưởng phòng và phòng còn người khác
   * @param account tài khoản điện nước của phòng (thành viên, người được đề nghị); null nếu không ở phòng
   */
  public record DepartureIssues(
      boolean needsHandover, Account account, List<UnpaidBill> unpaidBills) {}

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
   * Tìm hóa đơn. Các bộ lọc đều có thể bỏ trống.
   *
   * @param debtOnly chỉ hóa đơn chưa trả đã qua ngày thanh toán
   * @param stages chỉ các trạng thái này
   * @param pendingReportsOnly chỉ hóa đơn còn báo cáo chờ xét
   */
  public record Search(
      String roomId, boolean debtOnly, List<RoomUtilityBillStage> stages, Boolean pendingReportsOnly) {
    /** Bộ lọc theo phòng và chỉ lấy nợ quá hạn. */
    public Search(String roomId, boolean debtOnly) {
      this(roomId, debtOnly, null, null);
    }
  }

  /**
   * Tìm hóa đơn ở màn BQL, phân trang ở máy chủ. Các bộ lọc đều có thể bỏ trống.
   *
   * @param debtOnly chỉ hóa đơn chưa trả đã qua ngày thanh toán
   * @param stages chỉ các trạng thái này
   * @param pendingReportsOnly chỉ hóa đơn còn báo cáo chờ xét
   * @param stayTermId kỳ lưu trú chứa ngày bắt đầu kỳ hóa đơn; bỏ trống hoặc "all" = mọi kỳ
   * @param page trang, tính từ 0 (mặc định 0)
   * @param size số dòng mỗi trang, 1–100 (mặc định 20)
   * @param sortBy khóa cột: roomCode | period | amount | dueAt; bỏ trống = kỳ mới nhất trước
   * @param sortDirection asc | desc
   */
  public record ManagementSearch(
      String roomId,
      boolean debtOnly,
      List<RoomUtilityBillStage> stages,
      Boolean pendingReportsOnly,
      String stayTermId,
      @Min(0) Integer page,
      @Min(1) @Max(100) Integer size,
      String sortBy,
      String sortDirection) {
    public ManagementSearch {
      page = page == null ? 0 : page;
      size = size == null ? 20 : size;
    }
  }

  /** Một mốc thời gian của hóa đơn; reached = đã tới mốc (theo giờ máy chủ). */
  public record Milestone(BillMilestoneKey key, Instant at, boolean reached) {}

  /** Tiền của một bậc giá trong hóa đơn. */
  public record ChargeLine(
      BigDecimal from, BigDecimal to, BigDecimal quantity, BigDecimal unitPrice, BigDecimal amount) {}

  /**
   * Tiền của một loại (điện hoặc nước) trong hóa đơn.
   *
   * @param commodity ELECTRICITY | WATER
   * @param unit đơn vị sản lượng (kWh, m³)
   * @param consumption sản lượng tính tiền
   * @param amount thành tiền của loại này
   * @param lines tiền từng bậc giá
   */
  public record Charge(
      String commodity, String unit, BigDecimal consumption, BigDecimal amount, List<ChargeLine> lines) {}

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
      /** Tổng tiền = tổng {@link #charges}. */
      BigDecimal amount,
      /** Tiền điện, tiền nước (rỗng với hóa đơn quyết toán không phát sinh tiền). */
      List<Charge> charges,
      /** PENDING | OVERDUE | PAID. */
      String status,
      Instant paidAt,
      String pricingSnapshot,
      boolean finalSettlement,
      /** Chưa thanh toán | Quá hạn | Đã thanh toán | Thanh toán quá hạn. */
      RoomUtilityBillStage stage,
      List<Milestone> milestones,
      /** Mốc sắp tới gần nhất (null nếu đã đóng hoặc đã qua mọi mốc). */
      Milestone nextMilestone,
      /** Hết thời gian được đóng trễ; chưa đóng sau mốc này là quá hạn. */
      Instant lateUntil,
      /** Số ngày đã qua ngày thanh toán (0 nếu chưa qua hoặc đã đóng). */
      long overdueDays,
      // Chia tiền tham khảo và quyền thanh toán
      int memberCount,
      /** Số tiền mỗi người (tham khảo, làm tròn lên 1.000 ₫). */
      BigDecimal sharePerMember,
      /** Người xem là thành viên phòng và hóa đơn chưa đóng. */
      boolean canPay,
      // Báo cáo
      boolean canReport,
      List<Member> reportableMembers,
      /** Báo cáo của người xem cho hóa đơn này (null nếu chưa gửi). */
      Report myReport,
      /** Người xem đang bị báo trong một báo cáo chưa bị bác bỏ. */
      boolean reportedAgainstMe,
      int reportCount,
      int pendingReportCount,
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
      List<Charge> charges,
      String pricingSnapshot) {}

  /** Một lần bàn giao trưởng phòng. */
  public record Handover(
      String id,
      String previousRepresentativeId,
      String representativeId,
      String representativeName,
      String actorId,
      String actorName,
      String action,
      Instant createdAt) {}
}
