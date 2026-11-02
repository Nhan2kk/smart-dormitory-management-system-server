package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.RoomUtilityService;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityDisciplineService;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityReportService;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityViolationService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * API điện nước phòng cho BQL. Quy ước: đọc dữ liệu dùng POST (body chứa bộ lọc), đổi trạng thái
 * dùng PATCH; không dùng GET.
 */
@RestController
@RequestMapping("/management/room-utilities")
@RequiredArgsConstructor
@PreAuthorize(
    "(hasRole('ADMIN') or hasRole('EMPLOYEE')) and (hasRole('ADMIN') or"
        + " hasAuthority('hoa_don.quan_ly') or hasAuthority('iot.quan_ly'))")
/** API điện nước theo phòng cho ban quản lý: đại diện, chốt kỳ, hóa đơn, vi phạm. */
public class RoomUtilityManagementController {
  private final RoomUtilityService service;
  private final RoomUtilityReportService reports;
  private final RoomUtilityViolationService violations;
  private final RoomUtilityDisciplineService discipline;

  /** Tài khoản điện nước của các phòng (đại diện, mốc chốt, công nợ). */
  @ReadRateLimit(key = "roomUtilityManagement.rooms")
  @PostMapping("/rooms")
  public List<Account> rooms() {
    return service.roomAccounts();
  }

  /** Tài khoản điện nước của một phòng. */
  @PostMapping("/detail")
  public Account detail(@Valid @RequestBody RoomId r) {
    return service.detail(r.roomId());
  }

  /** Chỉ định trưởng phòng đóng tiền điện nước. */
  @PostMapping("/assign")
  public Account assign(@Valid @RequestBody Assignment r) {
    return service.assign(r);
  }

  /** Xác nhận công nợ điện nước của phòng. */
  @PostMapping("/confirm-debt")
  public Account confirm(@Valid @RequestBody Confirmation r) {
    return service.confirmDebt(r);
  }

  /** Khởi tạo mốc đầu kỳ điện nước cho phòng. */
  @PostMapping("/initialize")
  public Account initialize(@Valid @RequestBody Initialize r) {
    return service.initialize(r);
  }

  /** Khởi tạo mốc đầu kỳ cho nhiều phòng (sau khi BQL xem gợi ý ở màn trạng thái). */
  @PostMapping("/initialize-many")
  public List<Account> initializeMany(@Valid @RequestBody InitializeMany r) {
    return service.initializeMany(r.rooms());
  }

  /** Trạng thái chốt của từng phòng: sẵn sàng hay còn thiếu điều kiện gì. */
  @ReadRateLimit(key = "roomUtilityManagement.closingStatus")
  @PostMapping("/closing-status")
  public List<ClosingStatus> closingStatus() {
    return service.closingStatuses();
  }

  /** Lịch sử bàn giao người đại diện của phòng. */
  @ReadRateLimit(key = "roomUtilityManagement.history")
  @PostMapping("/history")
  public List<Handover> history(@Valid @RequestBody RoomId r) {
    return service.history(r.roomId());
  }

  /** Xem trước hóa đơn điện nước tới mốc chốt (sản lượng, tiền, hạn đóng). */
  @PostMapping("/preview")
  public Preview preview(@Valid @RequestBody Issue r) {
    return service.preview(r);
  }

  /** Phát hành hóa đơn điện nước tới mốc chốt. */
  @PostMapping("/issue")
  public Bill issue(@Valid @RequestBody Issue r) {
    return service.issue(r);
  }

  /** Tìm hóa đơn: lọc phòng, quá hạn còn nợ, giai đoạn, trạng thái dịch vụ, còn báo cáo chờ xét. */
  @ReadRateLimit(key = "roomUtilityManagement.search")
  @PostMapping("/search")
  public List<Bill> search(@RequestBody Search r) {
    return service.search(r);
  }

  /** Chi tiết một hóa đơn. */
  @PostMapping("/bill")
  public Bill bill(@Valid @RequestBody Id r) {
    return service.bill(r.id());
  }

  /** Thu tiền mặt tại văn phòng BQL, kèm số biên lai và chứng từ đã upload qua /attachments. */
  @PostMapping("/cash-payment")
  public Bill cashPayment(@Valid @RequestBody CashPayment r) {
    return service.cashPayment(r);
  }

  // ── Báo cáo tách trách nhiệm ────────────────────────────────────────────────────────

  /** Báo cáo của một hóa đơn. */
  @ReadRateLimit(key = "roomUtilityManagement.reports")
  @PostMapping("/reports")
  public List<Report> reports(@Valid @RequestBody Id r) {
    return reports.forBill(r.id());
  }

  /** Hàng đợi báo cáo chờ xét, cũ nhất trước. */
  @ReadRateLimit(key = "roomUtilityManagement.pendingReports")
  @PostMapping("/reports/pending")
  public List<Report> pendingReports() {
    return reports.pending();
  }

  /** Chấp nhận hoặc bác bỏ một báo cáo (bắt buộc lý do). */
  @PatchMapping("/reports/review")
  public Report review(@Valid @RequestBody ReportReview r) {
    return reports.review(r);
  }

  // ── Lỗi vi phạm ─────────────────────────────────────────────────────────────────────

  /** Các vi phạm đóng tiền điện nước (quá hạn) theo bộ lọc. */
  @ReadRateLimit(key = "roomUtilityManagement.violations")
  @PostMapping("/violations")
  public List<Violation> violations(@RequestBody(required = false) ViolationSearch r) {
    return violations.search(r);
  }

  /** Thu hồi một lỗi vi phạm (bắt buộc lý do). */
  @PatchMapping("/violations/revoke")
  public Violation revoke(@Valid @RequestBody ViolationRevoke r) {
    return violations.revoke(r);
  }

  // ── Tạm ngưng dịch vụ: BQL thao tác ngoài thực tế rồi xác nhận ──────────────────────

  /** Xác nhận đã tạm ngưng điện nước của phòng. */
  @PatchMapping("/service/suspend")
  public Bill suspend(@Valid @RequestBody ServiceAction r) {
    return service.confirmSuspended(r);
  }

  /** Quyết định không tạm ngưng (bắt buộc lý do). */
  @PatchMapping("/service/skip")
  public Bill skip(@Valid @RequestBody ServiceAction r) {
    return service.skipSuspension(r);
  }

  /** Xác nhận đã khôi phục điện nước sau khi phòng đóng tiền. */
  @PatchMapping("/service/restore")
  public Bill restore(@Valid @RequestBody ServiceAction r) {
    return service.confirmRestored(r);
  }

  // ── Đề nghị kỷ luật ─────────────────────────────────────────────────────────────────

  /** Đề xuất kỷ luật do vi phạm đóng tiền nhiều lần. */
  @ReadRateLimit(key = "roomUtilityManagement.disciplineProposals")
  @PostMapping("/discipline-proposals")
  public List<Discipline> disciplineProposals(@RequestBody(required = false) DisciplineSearch r) {
    return discipline.search(r);
  }

  /** Đánh dấu đã xử lý một đề nghị kỷ luật, kèm ghi chú cách xử lý. */
  @PatchMapping("/discipline-proposals/handle")
  public Discipline handle(@Valid @RequestBody DisciplineHandle r) {
    return discipline.handle(r);
  }
}
