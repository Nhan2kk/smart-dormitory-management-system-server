package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.RoomUtilityService;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityReportService;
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
        + " hasAnyAuthority('hoa_don_dien_nuoc.xem', 'hoa_don_dien_nuoc.quan_ly'))")
/** API điện nước theo phòng cho ban quản lý: đại diện, chốt kỳ, hóa đơn, vi phạm. */
public class RoomUtilityManagementController {
  private final RoomUtilityService service;
  private final RoomUtilityReportService reports;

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
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('hoa_don_dien_nuoc.quan_ly')")
  @PostMapping("/assign")
  public Account assign(@Valid @RequestBody Assignment r) {
    return service.assign(r);
  }

  /** Xác nhận công nợ điện nước của phòng. */
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('hoa_don_dien_nuoc.quan_ly')")
  @PostMapping("/confirm-debt")
  public Account confirm(@Valid @RequestBody Confirmation r) {
    return service.confirmDebt(r);
  }

  /** Khởi tạo mốc đầu kỳ điện nước cho phòng. */
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('hoa_don_dien_nuoc.quan_ly')")
  @PostMapping("/initialize")
  public Account initialize(@Valid @RequestBody Initialize r) {
    return service.initialize(r);
  }

  /** Khởi tạo mốc đầu kỳ cho nhiều phòng (sau khi BQL xem gợi ý ở màn trạng thái). */
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('hoa_don_dien_nuoc.quan_ly')")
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
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('hoa_don_dien_nuoc.quan_ly')")
  @PostMapping("/preview")
  public Preview preview(@Valid @RequestBody Issue r) {
    return service.preview(r);
  }

  /** Phát hành hóa đơn điện nước tới mốc chốt. */
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('hoa_don_dien_nuoc.quan_ly')")
  @PostMapping("/issue")
  public Bill issue(@Valid @RequestBody Issue r) {
    return service.issue(r);
  }

  /** Tìm hóa đơn theo trang: lọc phòng, quá hạn còn nợ, trạng thái, còn báo cáo chờ xét, kỳ lưu trú. */
  @ReadRateLimit(key = "roomUtilityManagement.search")
  @PostMapping("/search")
  public PageResponse<Bill> search(@Valid @RequestBody ManagementSearch r) {
    return service.searchPage(r);
  }

  /** Chi tiết một hóa đơn. */
  @PostMapping("/bill")
  public Bill bill(@Valid @RequestBody Id r) {
    return service.bill(r.id());
  }

  /** Thu tiền mặt tại văn phòng BQL, kèm số biên lai và chứng từ đã upload qua /attachments. */
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('hoa_don_dien_nuoc.quan_ly')")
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
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('hoa_don_dien_nuoc.quan_ly')")
  @PatchMapping("/reports/review")
  public Report review(@Valid @RequestBody ReportReview r) {
    return reports.review(r);
  }
}
