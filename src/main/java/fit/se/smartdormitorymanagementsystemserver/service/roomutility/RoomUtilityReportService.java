package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.enums.UtilityReportStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.UtilityReportType;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityReport;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityBillRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityReportRepository;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Báo cáo tách trách nhiệm trong phòng.
 *
 * <ul>
 *   <li>Ai gửi: thành viên của kỳ hóa đơn, từ lúc quá hạn tới lúc hết ân hạn.
 *   <li>Báo ai: trưởng phòng hoặc thành viên khác của kỳ, không báo chính mình. Loại báo cáo tự xác
 *       định theo người bị báo.
 *   <li>Mỗi người một báo cáo cho mỗi hóa đơn; đã rút thì được gửi lại.
 *   <li>BQL xét (chấp nhận / bác bỏ, bắt buộc lý do). Người bị báo không thấy tên người báo.
 * </ul>
 *
 * Sau khi xét hoặc rút, gọi lại RoomUtilityEscalationService để ghi lỗi nếu hóa đơn đang hoãn.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RoomUtilityReportService {
    private final EntityReferenceResolver references;
  private final RoomUtilityReportRepository reports;
  private final RoomUtilityBillRepository bills;
  private final RoomUtilityDirectory directory;
  private final RoomUtilityNotifier notifier;
  private final RoomUtilityEscalationService escalation;
  private final CurrentUserService current;
  private final RoomUtilityClock clock;

  /** Sinh viên gửi báo cáo về một người trong phòng. */
  public Report submit(ReportInput req) {
    current.requireStudent();
    String actor = current.getCurrentUserId();
    var b = lockedBill(req.billId());
    var members = directory.billMembers(b);
    if (!members.contains(actor))
      throw new ApiException(HttpStatus.FORBIDDEN, "Bạn không thuộc kỳ hóa đơn này");
    if (!b.isUnpaid()) throw conflict("Hóa đơn đã thanh toán");
    var now = clock.now();
    if (now.isBefore(b.getDueAt()))
      throw conflict("Chỉ gửi báo cáo khi hóa đơn đã quá hạn mà phòng chưa đóng");
    if (b.getViolationRecordedAt() != null
        || (b.getGraceEndsAt() != null && !now.isBefore(b.getGraceEndsAt())))
      throw conflict("Đã hết ân hạn, không thể gửi báo cáo cho kỳ này");
    String accused = req.accusedStudentId();
    if (actor.equals(accused)) throw conflict("Không thể tự báo cáo chính mình");
    if (!members.contains(accused)) throw conflict("Người bị báo không thuộc kỳ hóa đơn này");
    var existing = reports.findByBill_IdAndReporter_Id(b.getId(), actor).orElse(null);
    if (existing != null && existing.currentStatus() != UtilityReportStatus.WITHDRAWN)
      throw conflict("Bạn đã gửi báo cáo cho hóa đơn này");
    String representative = directory.representativeOf(b.roomId());
    if (representative == null) representative = b.representativeId();
    var r = existing == null ? new RoomUtilityReport() : existing;
    if (existing == null) {
      r.setId(UUID.randomUUID().toString());
      r.setBill(b);
      r.setRoom(references.room(b.roomId()));
      r.setReporter(references.student(actor));
    }
    r.setRepresentative(
        representative == null || representative.isBlank() ? null : references.student(representative));
    r.setAccusedStudent(references.student(accused));
    r.setType(
        accused.equals(representative)
            ? UtilityReportType.REPRESENTATIVE_COLLECTED
            : UtilityReportType.MEMBER_NOT_CONTRIBUTED);
    r.setStatus(UtilityReportStatus.PENDING);
    r.setContent(req.content().trim());
    r.setCreatedAt(now);
    r.setWithdrawnAt(null);
    r.setReviewedAt(null);
    r.setReviewedBy(null);
    r.setReviewNote(null);
    reports.save(r);
    String deadline = RoomUtilityNotifier.TIME.format(b.getGraceEndsAt());
    notifier.notifyStaff(
        b,
        "STAFF_REPORT:" + actor + ":" + now.toEpochMilli(),
        "Báo cáo mới cần xét · phòng " + b.getRoomCode(),
        directory.name(actor)
            + " báo "
            + directory.name(accused)
            + (r.getType() == UtilityReportType.REPRESENTATIVE_COLLECTED
                ? " (trưởng phòng) đã thu tiền nhưng chưa đóng: "
                : " không góp tiền điện nước: ")
            + r.getContent()
            + ". Cần xét trước "
            + deadline
            + ".");
    notifier.notifyStudents(
        b,
        "REPORTED:" + accused + ":" + now.toEpochMilli(),
        List.of(accused),
        "Bạn bị báo cáo chưa đóng tiền điện nước",
        "Một thành viên phòng "
            + b.getRoomCode()
            + " đã báo cáo bạn. Nếu BQL chấp nhận, chỉ bạn bị ghi lỗi vi phạm khi hết ân hạn ("
            + deadline
            + "). Hãy đóng "
            + RoomUtilityNotifier.money(b.getAmount())
            + " hoặc liên hệ BQL.");
    notifier.audit(
        "REPORT_ROOM_UTILITY_MEMBER", b.getId(), Map.of("accused", accused, "type", r.getType()));
    return dto(r, b, actor, false);
  }

  /** Người gửi rút báo cáo khi BQL chưa xét. */
  public Report withdraw(String reportId) {
    current.requireStudent();
    String actor = current.getCurrentUserId();
    var r = report(reportId);
    if (!r.reporterId().equals(actor))
      throw new ApiException(HttpStatus.FORBIDDEN, "Chỉ người gửi được rút báo cáo");
    if (r.currentStatus() != UtilityReportStatus.PENDING)
      throw conflict("Chỉ rút được báo cáo đang chờ xét");
    var b = lockedBill(r.billId());
    r.setStatus(UtilityReportStatus.WITHDRAWN);
    r.setWithdrawnAt(clock.now());
    notifier.audit("WITHDRAW_ROOM_UTILITY_REPORT", r.getId(), Map.of("billId", r.billId()));
    escalation.advance(b.getId(), clock.now());
    return dto(r, b, actor, false);
  }

  /** BQL chấp nhận hoặc bác bỏ một báo cáo. */
  public Report review(ReportReview req) {
    current.requireStaff();
    if (req.decision() != UtilityReportStatus.ACCEPTED
        && req.decision() != UtilityReportStatus.REJECTED)
      throw conflict("Chỉ chọn Chấp nhận hoặc Bác bỏ");
    var r = report(req.id());
    if (r.currentStatus() != UtilityReportStatus.PENDING)
      throw conflict("Báo cáo này không còn ở trạng thái chờ xét");
    var b = lockedBill(r.billId());
    if (b.getViolationRecordedAt() != null)
      throw conflict("Hóa đơn đã ghi lỗi, không thể xét báo cáo này");
    var now = clock.now();
    r.setStatus(req.decision());
    r.setReviewedAt(now);
    r.setReviewedBy(references.user(current.getCurrentUserId()));
    r.setReviewNote(req.note().trim());
    boolean accepted = req.decision() == UtilityReportStatus.ACCEPTED;
    notifier.notifyStudents(
        b,
        "REPORT_REVIEWED:" + r.getId() + ":" + now.toEpochMilli(),
        List.of(r.reporterId(), r.accused()),
        accepted ? "BQL đã chấp nhận báo cáo" : "BQL đã bác bỏ báo cáo",
        (accepted
                ? "Khi hết ân hạn mà phòng chưa đóng, chỉ "
                    + directory.name(r.accused())
                    + " bị ghi lỗi vi phạm."
                : "Báo cáo về " + directory.name(r.accused()) + " không được tính.")
            + " Lý do: "
            + r.getReviewNote());
    notifier.audit(
        "REVIEW_ROOM_UTILITY_REPORT", r.getId(), Map.of("decision", r.getStatus(), "note", r.getReviewNote()));
    escalation.advance(b.getId(), now);
    return dto(r, b, current.getCurrentUserId(), true);
  }

  /** Báo cáo của một hóa đơn: BQL thấy tất cả; sinh viên thấy báo cáo mình gửi và báo cáo về mình. */
  public List<Report> forBill(String billId) {
    var b =
        bills
            .findById(billId)
            .orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hóa đơn phòng"));
    boolean staff = current.requireCurrentUser().getRole() != UserRole.STUDENT;
    if (staff) current.requireStaff();
    String actor = current.getCurrentUserId();
    if (!staff
        && !directory.billMembers(b).contains(actor)
        && !directory.members(b.roomId()).contains(actor))
      throw new ApiException(HttpStatus.FORBIDDEN, "Bạn không thuộc hóa đơn phòng này");
    return reports.findByBill_IdOrderByCreatedAtAsc(billId).stream()
        .filter(r -> staff || r.reporterId().equals(actor) || r.accused().equals(actor))
        .map(r -> dto(r, b, actor, staff))
        .toList();
  }

  /** Hàng đợi báo cáo chờ xét cho BQL, cũ nhất trước. */
  public List<Report> pending() {
    current.requireStaff();
    String actor = current.getCurrentUserId();
    var list =
        reports.findAllByOrderByCreatedAtDesc().stream()
            .filter(r -> r.currentStatus() == UtilityReportStatus.PENDING)
            .toList();
    var result = new ArrayList<Report>();
    for (int i = list.size() - 1; i >= 0; i--) {
      var r = list.get(i);
      bills.findById(r.billId()).ifPresent(b -> result.add(dto(r, b, actor, true)));
    }
    return result;
  }

  /**
   * Chuyển báo cáo sang DTO theo người xem. Người bị báo (không phải người gửi, không phải BQL) không
   * thấy người gửi.
   */
  public Report dto(RoomUtilityReport r, RoomUtilityBill b, String viewer, boolean staff) {
    boolean mine = r.reporterId().equals(viewer);
    boolean aboutMe = r.accused().equals(viewer);
    boolean showReporter = staff || mine;
    return new Report(
        r.getId(),
        r.billId(),
        r.roomId(),
        b.getRoomCode(),
        r.currentType(),
        r.currentStatus(),
        showReporter ? r.reporterId() : null,
        showReporter ? directory.name(r.reporterId()) : null,
        r.accused(),
        directory.name(r.accused()),
        r.getContent(),
        r.getCreatedAt(),
        r.getReviewedAt(),
        r.reviewedById() == null ? null : directory.name(r.reviewedById()),
        r.getReviewNote(),
        b.getGraceEndsAt(),
        mine,
        aboutMe);
  }

  /** Phản ánh theo id; không thấy thì 404. */
  private RoomUtilityReport report(String id) {
    return reports
        .findById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy báo cáo"));
  }

  /** Hóa đơn điện nước theo id, khóa ghi. */
  private RoomUtilityBill lockedBill(String id) {
    return bills
        .findLockedById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hóa đơn phòng"));
  }

  /** Lỗi 409 với thông điệp. */
  private static ApiException conflict(String text) {
    return new ApiException(HttpStatus.CONFLICT, text);
  }
}
