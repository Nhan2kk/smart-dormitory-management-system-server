package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityReport;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityReportRepository;
import fit.se.smartdormitorymanagementsystemserver.service.AttachmentService;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Dựng DTO hóa đơn cho UI theo người đang xem: trạng thái, tiền điện/nước, các mốc, số tiền mỗi
 * người, quyền thanh toán và quyền báo cáo.
 */
@Component
@RequiredArgsConstructor
public class RoomUtilityBillAssembler {
  /** Số tiền mỗi người làm tròn lên tới bội số này (đồng). */
  private static final BigDecimal SHARE_ROUNDING = BigDecimal.valueOf(1000);

  private final RoomUtilityDirectory directory;
  private final BillMilestoneCalculator calculator;
  private final RoomUtilityReportRepository reports;
  private final RoomUtilityReportService reportService;
  private final AttachmentService attachments;
  private final CurrentUserService current;
  private final RoomUtilityClock clock;
  private final RoomUtilityChargeReader charges;

  /** Hóa đơn điện nước trả về: giai đoạn, các mốc, thành viên, phản ánh và quyền thanh toán theo người xem. */
  public Bill toDto(RoomUtilityBill b) {
    return toDtos(List.of(b)).get(0);
  }

  /**
   * Dựng DTO cho cả một trang hóa đơn: người xem xác định một lần, báo cáo của mọi hóa đơn đọc bằng một truy vấn,
   * thành viên đang ở của mỗi phòng đọc một lần cho cả trang.
   */
  public List<Bill> toDtos(List<RoomUtilityBill> bills) {
    if (bills.isEmpty()) return List.of();
    String viewer = viewerId();
    var view = new View(clock.now(), viewer, viewer != null && isStaff(), reportsOf(bills), new HashMap<>());
    return bills.stream().map(b -> toDto(b, view)).toList();
  }

  /** Báo cáo của các hóa đơn theo id hóa đơn, cũ nhất trước. */
  private Map<String, List<RoomUtilityReport>> reportsOf(List<RoomUtilityBill> bills) {
    var ids = bills.stream().map(RoomUtilityBill::getId).toList();
    return reports.findByBill_IdInOrderByCreatedAtAsc(ids).stream()
        .collect(Collectors.groupingBy(RoomUtilityReport::billId));
  }

  /**
   * Dữ liệu dùng chung khi dựng DTO cho một lượt xem.
   *
   * @param membersByRoom thành viên đang ở theo phòng, đọc khi cần lần đầu
   */
  private record View(
      Instant now,
      String viewer,
      boolean staff,
      Map<String, List<RoomUtilityReport>> reportsByBill,
      Map<String, List<String>> membersByRoom) {
    /** Báo cáo của hóa đơn, cũ nhất trước. */
    List<RoomUtilityReport> reportsOf(RoomUtilityBill b) {
      return reportsByBill.getOrDefault(b.getId(), List.of());
    }
  }

  /** DTO của một hóa đơn trong lượt xem {@code view}. */
  private Bill toDto(RoomUtilityBill b, View view) {
    var now = view.now();
    String viewer = view.viewer();
    boolean staff = view.staff();
    String representative = directory.representativeOf(b.roomId());
    if (representative == null) representative = b.representativeId();
    var billMembers = directory.billMembers(b);
    boolean unpaid = b.isUnpaid();

    // Mốc thời gian và mốc tiếp theo.
    var milestones = milestones(b, now);
    Milestone next =
        unpaid ? milestones.stream().filter(m -> !m.reached()).findFirst().orElse(null) : null;

    // Thành viên nào đang ở phòng cũng được đóng thay cả phòng.
    boolean canPay =
        unpaid
            && viewer != null
            && view.membersByRoom().computeIfAbsent(b.roomId(), directory::members).contains(viewer);

    // Báo cáo.
    var billReports = view.reportsOf(b);
    var mine =
        billReports.stream()
            .filter(r -> viewer != null && r.reporterId().equals(viewer))
            .findFirst()
            .map(r -> reportService.dto(r, b, viewer, staff))
            .orElse(null);
    boolean againstMe =
        billReports.stream()
            .anyMatch(
                r ->
                    r.accused().equals(viewer)
                        && (r.currentStatus() == UtilityReportStatus.PENDING
                            || r.currentStatus() == UtilityReportStatus.ACCEPTED));
    int pendingCount =
        (int)
            billReports.stream()
                .filter(r -> r.currentStatus() == UtilityReportStatus.PENDING)
                .count();
    // Mở nhận báo cáo khi đã qua ngày thanh toán mà phòng chưa đóng.
    boolean reportWindowOpen = unpaid && !now.isBefore(b.getDueAt());
    boolean canReport =
        !staff
            && viewer != null
            && reportWindowOpen
            && billMembers.contains(viewer)
            && billMembers.size() > 1
            && (mine == null || mine.status() == UtilityReportStatus.WITHDRAWN);
    List<Member> reportable =
        canReport
            ? billMembers.stream()
                .filter(id -> !id.equals(viewer))
                .map(id -> new Member(id, directory.name(id)))
                .toList()
            : List.of();

    List<AttachmentSummaryResponse> proofs =
        b.getCashProofIds() == null || b.getCashProofIds().isBlank()
            ? List.of()
            : attachments.resolveSummaries(Arrays.asList(b.getCashProofIds().split(",")));

    return new Bill(
        b.getId(),
        b.roomId(),
        b.getRoomCode(),
        b.getPeriodFrom(),
        b.getPeriodTo(),
        b.getIssuedAt(),
        b.getDueAt(),
        representative,
        directory.name(representative),
        b.getElectricityKwh(),
        b.getWaterM3(),
        b.getAmount(),
        charges.read(b.getPricingSnapshot()),
        b.getStatus(),
        b.getPaidAt(),
        b.getPricingSnapshot(),
        b.isFinalSettlement(),
        b.computeStage(),
        milestones,
        next,
        b.lateUntil(),
        unpaid ? calculator.daysPastDue(b.getDueAt(), now) : 0,
        billMembers.size(),
        share(b.getAmount(), billMembers.size()),
        canPay,
        canReport,
        reportable,
        mine,
        againstMe,
        billReports.size(),
        pendingCount,
        b.getPaymentMethod(),
        b.paidById(),
        b.paidById() == null ? null : directory.name(b.paidById()),
        b.getCashReceiptNo(),
        b.getCashNote(),
        proofs);
  }

  /** Các mốc của hóa đơn theo thứ tự; bỏ qua mốc chưa có (hóa đơn cũ chưa được bổ sung mốc). */
  private List<Milestone> milestones(RoomUtilityBill b, Instant now) {
    var list = new ArrayList<Milestone>();
    add(list, BillMilestoneKey.DUE_SOON, b.getDueSoonAt(), now);
    add(list, BillMilestoneKey.DUE, b.getDueAt(), now);
    if (b.getGraceEndsAt() != null && b.getGraceEndsAt().isAfter(b.getDueAt()))
      add(list, BillMilestoneKey.LATE_END, b.getGraceEndsAt(), now);
    return list;
  }

  /** Thêm một mốc (đánh dấu đã qua) nếu có thời điểm. */
  private static void add(List<Milestone> list, BillMilestoneKey key, Instant at, Instant now) {
    if (at != null) list.add(new Milestone(key, at, !now.isBefore(at)));
  }

  /** Tổng tiền chia đều cho số thành viên, làm tròn lên 1.000 ₫. */
  public static BigDecimal share(BigDecimal amount, int members) {
    if (members <= 0) return amount;
    return amount
        .divide(BigDecimal.valueOf(members).multiply(SHARE_ROUNDING), 0, RoundingMode.CEILING)
        .multiply(SHARE_ROUNDING);
  }

  /** Người đang xem; null khi gọi từ webhook ngân hàng (không đăng nhập). */
  private String viewerId() {
    if (SecurityContextHolder.getContext().getAuthentication()
        instanceof AnonymousAuthenticationToken) return null;
    try {
      return current.getCurrentUserId();
    } catch (ApiException e) {
      return null;
    }
  }

  /** Người xem là nhân viên/quản trị. */
  private boolean isStaff() {
    var user = current.requireCurrentUser();
    return user != null && user.getRole() != UserRole.STUDENT;
  }
}
