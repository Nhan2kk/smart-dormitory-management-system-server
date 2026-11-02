package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityReportRepository;
import fit.se.smartdormitorymanagementsystemserver.service.AttachmentService;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Dựng DTO hóa đơn cho UI theo người đang xem: giai đoạn, các mốc, mốc tiếp theo, số tiền mỗi người,
 * quyền thanh toán, quyền báo cáo, người bị ghi lỗi, trạng thái dịch vụ.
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
  private final RoomUtilityViolationService violations;
  private final AttachmentService attachments;
  private final CurrentUserService current;
  private final RoomUtilityClock clock;

  /** Hóa đơn điện nước trả về: giai đoạn, các mốc, thành viên, phản ánh và quyền thanh toán theo người xem. */
  public Bill toDto(RoomUtilityBill b) {
    var now = clock.now();
    String viewer = viewerId();
    boolean staff = viewer != null && isStaff();
    String representative = directory.representativeOf(b.roomId());
    if (representative == null) representative = b.representativeId();
    var billMembers = directory.billMembers(b);
    boolean unpaid = b.isUnpaid();

    // Mốc thời gian và mốc tiếp theo.
    var milestones = milestones(b, now);
    Milestone next =
        unpaid ? milestones.stream().filter(m -> !m.reached()).findFirst().orElse(null) : null;

    // Ai được thanh toán: trước hạn chỉ trưởng phòng, quá hạn mọi thành viên đang ở phòng.
    var payableBy =
        RoomUtilityBill.STATUS_OVERDUE.equals(b.getStatus())
            ? RoomUtilityPayer.ALL_MEMBERS
            : RoomUtilityPayer.REPRESENTATIVE_ONLY;
    boolean canPay =
        unpaid
            && viewer != null
            && directory.members(b.roomId()).contains(viewer)
            && (viewer.equals(representative) || payableBy == RoomUtilityPayer.ALL_MEMBERS);

    // Báo cáo.
    var billReports = reports.findByBill_IdOrderByCreatedAtAsc(b.getId());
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
    boolean reportWindowOpen =
        unpaid
            && !now.isBefore(b.getDueAt())
            && b.getViolationRecordedAt() == null
            && (b.getGraceEndsAt() == null || now.isBefore(b.getGraceEndsAt()));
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
        b.getStatus(),
        b.getPaidAt(),
        b.getPricingSnapshot(),
        b.isFinalSettlement(),
        b.computeStage(),
        milestones,
        next,
        unpaid ? calculator.overdueDays(b.getDueAt(), now) : 0,
        billMembers.size(),
        share(b.getAmount(), billMembers.size()),
        payableBy,
        canPay,
        canReport,
        b.getGraceEndsAt(),
        reportable,
        mine,
        againstMe,
        billReports.size(),
        pendingCount,
        b.getViolationTarget(),
        b.getViolationRecordedAt(),
        b.getViolationReviewHeldAt(),
        b.getViolationRecordedAt() == null ? List.of() : violations.ofBill(b.getId()),
        Boolean.TRUE.equals(b.getSuspensionEnabled()),
        b.currentServiceState(),
        b.getSuspensionProposedAt(),
        b.getServiceSuspendedAt(),
        b.getRestoreRequestedAt(),
        b.getServiceRestoredAt(),
        b.getServiceNote(),
        b.getDisciplineProposedAt(),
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
    add(list, BillMilestoneKey.FINAL_WARNING, b.getFinalWarningAt(), now);
    add(list, BillMilestoneKey.GRACE_END, b.getGraceEndsAt(), now);
    add(list, BillMilestoneKey.DISCIPLINE, b.getDisciplineAt(), now);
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
