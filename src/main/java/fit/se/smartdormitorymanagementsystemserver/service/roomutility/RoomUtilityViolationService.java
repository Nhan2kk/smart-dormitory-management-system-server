package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityReport;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityViolation;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityReportRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityViolationRepository;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ghi lỗi vi phạm nội quy tài chính khi hết ân hạn, thu hồi lỗi và tra cứu lỗi.
 *
 * <p>Quy tắc chọn người bị ghi lỗi:
 *
 * <ol>
 *   <li>Có báo cáo được BQL chấp nhận: chỉ những người bị báo.
 *   <li>Không có: mọi thành viên của kỳ hóa đơn.
 * </ol>
 *
 * Báo cáo còn chờ xét thì không được gọi hàm ghi lỗi (RoomUtilityEscalationService hoãn lại).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RoomUtilityViolationService {
    private final EntityReferenceResolver references;
  private final RoomUtilityViolationRepository violations;
  private final RoomUtilityReportRepository reports;
  private final RoomUtilityDirectory directory;
  private final RoomUtilityNotifier notifier;
  private final RoomUtilityDisciplineService discipline;
  private final RoomUtilitySuspensionService suspension;
  private final BillMilestoneCalculator calculator;
  private final CurrentUserService current;

  /** Người bị ghi lỗi của hóa đơn kèm lý do và báo cáo dẫn tới lỗi (nếu có). */
  private record Target(String studentId, ViolationReason reason, String reportId) {}

  /** Ghi lỗi cho hóa đơn đã hết ân hạn, rồi đề nghị tạm ngưng và kiểm tra tái phạm. */
  public void record(RoomUtilityBill b, RoomUtilityPolicy policy, Instant now) {
    var accepted =
        reports.findByBill_IdOrderByCreatedAtAsc(b.getId()).stream()
            .filter(r -> r.currentStatus() == UtilityReportStatus.ACCEPTED)
            .toList();
    List<Target> targets = accepted.isEmpty() ? wholeRoom(b) : reported(accepted);
    var already =
        violations.findByBill_Id(b.getId()).stream()
            .map(RoomUtilityViolation::studentId)
            .collect(Collectors.toSet());
    int overdueDays = (int) calculator.overdueDays(b.getDueAt(), now);
    for (var t : targets) {
      if (already.contains(t.studentId())) continue;
      violations.save(violation(b, t, overdueDays, now));
      notifier.notifyStudents(
          b,
          "VIOLATION:" + t.studentId(),
          List.of(t.studentId()),
          "Bạn bị ghi lỗi vi phạm nội quy tài chính",
          reasonText(t.reason(), overdueDays)
              + " Lỗi được ghi vào hồ sơ và có thể ảnh hưởng điểm rèn luyện. Phòng "
              + b.getRoomCode()
              + " còn nợ "
              + RoomUtilityNotifier.money(b.getAmount())
              + ".");
    }
    var targetIds = targets.stream().map(Target::studentId).toList();
    b.setViolationRecordedAt(now);
    b.setViolationTarget(accepted.isEmpty() ? ViolationTarget.ROOM : ViolationTarget.REPORTED_MEMBERS);
    if (!accepted.isEmpty())
      notifier.notifyStudents(
          b,
          "VIOLATION_ROOM",
          directory.billRecipients(b).stream().filter(id -> !targetIds.contains(id)).toList(),
          "Đã ghi lỗi cho người bị báo cáo",
          "BQL đã chấp nhận báo cáo, chỉ "
              + names(targetIds)
              + " bị ghi lỗi. Phòng "
              + b.getRoomCode()
              + " vẫn cần đóng "
              + RoomUtilityNotifier.money(b.getAmount())
              + ".");
    notifier.notifyStaff(
        b,
        "STAFF_VIOLATION",
        "Đã ghi lỗi vi phạm phòng " + b.getRoomCode(),
        "Ghi lỗi cho "
            + (accepted.isEmpty() ? "toàn bộ thành viên phòng " : "người bị báo cáo ")
            + names(targetIds)
            + " (quá hạn "
            + overdueDays
            + " ngày, nợ "
            + RoomUtilityNotifier.money(b.getAmount())
            + ").");
    notifier.audit(
        "RECORD_ROOM_UTILITY_VIOLATION",
        b.getId(),
        Map.of("target", b.getViolationTarget(), "students", targetIds, "overdueDays", overdueDays));
    suspension.proposeAfterViolation(b, now);
    discipline.checkRepeatedViolations(b, targetIds, policy, now);
  }

  /** BQL thu hồi một lỗi (khiếu nại đúng, ghi nhầm). Lỗi đã thu hồi không tính tái phạm. */
  public Violation revoke(ViolationRevoke req) {
    current.requireStaff();
    var v =
        violations
            .findById(req.id())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy lỗi vi phạm"));
    if (v.currentStatus() == ViolationStatus.REVOKED)
      throw new ApiException(HttpStatus.CONFLICT, "Lỗi này đã được thu hồi");
    v.setStatus(ViolationStatus.REVOKED);
    v.setRevokedAt(Instant.now());
    v.setRevokedBy(references.user(current.getCurrentUserId()));
    v.setRevokeReason(req.reason().trim());
    notifier.enqueue(
        "ROOM_UTILITY:VIOLATION_REVOKED:" + v.getId(),
        List.of(v.studentId()),
        "Lỗi vi phạm đã được thu hồi",
        "BQL đã thu hồi lỗi chậm đóng điện nước phòng "
            + v.getRoomCode()
            + ". Lý do: "
            + v.getRevokeReason(),
        RoomUtilityNotifier.STUDENT_PATH,
        v.billId(),
        false);
    notifier.audit("REVOKE_ROOM_UTILITY_VIOLATION", v.getId(), Map.of("reason", v.getRevokeReason()));
    return dto(v);
  }

  /** Danh sách lỗi cho BQL, lọc theo phòng nếu có. */
  public List<Violation> search(ViolationSearch req) {
    current.requireStaff();
    var list =
        req == null || req.roomId() == null || req.roomId().isBlank()
            ? violations.findAllByOrderByCreatedAtDesc()
            : violations.findByRoom_IdOrderByCreatedAtDesc(req.roomId());
    return list.stream().map(this::dto).toList();
  }

  /** Lỗi của chính sinh viên đang đăng nhập. */
  public List<Violation> mine() {
    current.requireStudent();
    return violations.findByStudent_IdOrderByCreatedAtDesc(current.getCurrentUserId()).stream()
        .map(this::dto)
        .toList();
  }

  /** Người bị ghi lỗi của một hóa đơn (để hiển thị trên thẻ hóa đơn). */
  public List<ViolatedStudent> ofBill(String billId) {
    return violations.findByBill_Id(billId).stream()
        .map(
            v ->
                new ViolatedStudent(
                    v.studentId(), directory.name(v.studentId()), v.getReason(), v.currentStatus()))
        .toList();
  }

  /** Lỗi vi phạm trả về. */
  public Violation dto(RoomUtilityViolation v) {
    return new Violation(
        v.getId(),
        v.billId(),
        v.roomId(),
        v.getRoomCode(),
        v.studentId(),
        directory.name(v.studentId()),
        directory.studentCode(v.studentId()),
        v.getReason(),
        v.currentStatus(),
        v.getAmount(),
        v.getOverdueDays(),
        v.getCreatedAt(),
        v.getRevokedAt(),
        v.revokedById() == null ? null : directory.name(v.revokedById()),
        v.getRevokeReason());
  }

  /** Mọi thành viên của kỳ hóa đơn là đối tượng ghi lỗi. */
  private List<Target> wholeRoom(RoomUtilityBill b) {
    return directory.billMembers(b).stream()
        .map(id -> new Target(id, ViolationReason.ROOM_UNPAID, null))
        .toList();
  }

  /** Mỗi người bị báo một lỗi; nhiều báo cáo cùng một người thì lấy báo cáo đầu tiên. */
  private List<Target> reported(List<RoomUtilityReport> accepted) {
    var byStudent = new LinkedHashMap<String, Target>();
    for (var r : accepted)
      byStudent.putIfAbsent(
          r.accused(),
          new Target(
              r.accused(),
              r.currentType() == UtilityReportType.REPRESENTATIVE_COLLECTED
                  ? ViolationReason.REPRESENTATIVE_COLLECTED
                  : ViolationReason.MEMBER_NOT_CONTRIBUTED,
              r.getId()));
    return List.copyOf(byStudent.values());
  }

  /** Lỗi vi phạm mới cho một người của kỳ hóa đơn quá hạn. */
  private RoomUtilityViolation violation(RoomUtilityBill b, Target t, int overdueDays, Instant now) {
    var v = new RoomUtilityViolation();
    v.setId(UUID.randomUUID().toString());
    v.setBill(b);
    v.setRoom(references.room(b.roomId()));
    v.setRoomCode(b.getRoomCode());
    v.setStudent(references.student(t.studentId()));
    v.setReason(t.reason());
    v.setReport(references.roomUtilityReport(t.reportId()));
    v.setStatus(ViolationStatus.ACTIVE);
    v.setAmount(b.getAmount());
    v.setOverdueDays(overdueDays);
    v.setCreatedAt(now);
    return v;
  }

  /** Mô tả lý do vi phạm. */
  private static String reasonText(ViolationReason reason, int overdueDays) {
    return switch (reason) {
      case ROOM_UNPAID -> "Phòng quá hạn đóng điện nước " + overdueDays + " ngày.";
      case REPRESENTATIVE_COLLECTED ->
          "BQL xác nhận bạn (trưởng phòng) đã thu tiền điện nước của thành viên nhưng chưa đóng.";
      case MEMBER_NOT_CONTRIBUTED ->
          "BQL xác nhận bạn chưa góp phần tiền điện nước của mình cho phòng.";
    };
  }

  /** Họ tên các tài khoản, phân tách bằng dấu phẩy. */
  private String names(List<String> ids) {
    return ids.stream().map(directory::name).collect(Collectors.joining(", "));
  }
}
