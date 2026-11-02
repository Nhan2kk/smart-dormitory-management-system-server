package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.DisciplineReason;
import fit.se.smartdormitorymanagementsystemserver.enums.DisciplineStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.ViolationStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityDisciplineProposal;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityDisciplineProposalRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityViolationRepository;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Đề nghị kỷ luật: hệ thống chỉ tạo đề nghị và báo BQL; BQL xử lý ngoài hệ thống (biên bản gửi Khoa,
 * trừ điểm rèn luyện, chấm dứt hợp đồng) rồi đánh dấu "Đã xử lý".
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RoomUtilityDisciplineService {
    private final EntityReferenceResolver references;
  private final RoomUtilityDisciplineProposalRepository proposals;
  private final RoomUtilityViolationRepository violations;
  private final RoomUtilityDirectory directory;
  private final RoomUtilityNotifier notifier;
  private final CurrentUserService current;

  /** Hóa đơn quá hạn quá lâu: đề nghị kỷ luật cả phòng (mỗi hóa đơn một lần). */
  public void proposeForOverdueBill(RoomUtilityBill b, long overdueDays, Instant now) {
    b.setDisciplineProposedAt(now);
    if (proposals.existsByBill_IdAndStudent_IdIsNullAndReason(
        b.getId(), DisciplineReason.OVERDUE_TOO_LONG)) return;
    proposals.save(proposal(b, null, DisciplineReason.OVERDUE_TOO_LONG, null, now));
    notifier.notifyBill(
        b,
        "DISCIPLINE",
        "Phòng bị đề nghị xử lý kỷ luật",
        "Phòng đã quá hạn đóng điện nước "
            + overdueDays
            + " ngày. BQL sẽ xem xét kỷ luật, có thể chấm dứt hợp đồng nội trú.",
        true);
    notifier.notifyStaff(
        b,
        "STAFF_DISCIPLINE",
        "Đề nghị kỷ luật phòng " + b.getRoomCode(),
        "Phòng "
            + b.getRoomCode()
            + " quá hạn "
            + overdueDays
            + " ngày, còn nợ "
            + RoomUtilityNotifier.money(b.getAmount())
            + ". Cần BQL quyết định xử lý.");
  }

  /**
   * Sau khi ghi lỗi: sinh viên nào có đủ {@code policy.disciplineViolationCount()} lỗi còn hiệu lực
   * trong {@code policy.disciplineWindowMonths()} tháng gần nhất (tính cả lỗi vừa ghi) thì đề nghị kỷ
   * luật riêng sinh viên đó.
   */
  public void checkRepeatedViolations(
      RoomUtilityBill b, List<String> studentIds, RoomUtilityPolicy policy, Instant now) {
    Instant since =
        ZonedDateTime.ofInstant(now, BillMilestoneCalculator.ZONE)
            .minusMonths(policy.disciplineWindowMonths())
            .toInstant();
    for (String studentId : studentIds) {
      long count =
          violations.findByStudent_IdAndCreatedAtAfter(studentId, since).stream()
              .filter(v -> v.currentStatus() == ViolationStatus.ACTIVE)
              .count();
      if (count < policy.disciplineViolationCount()) continue;
      if (proposals.existsByBill_IdAndStudent_IdAndReason(
          b.getId(), studentId, DisciplineReason.REPEATED_VIOLATIONS)) continue;
      proposals.save(
          proposal(b, studentId, DisciplineReason.REPEATED_VIOLATIONS, (int) count, now));
      notifier.notifyStudents(
          b,
          "REPEAT:" + studentId,
          List.of(studentId),
          "Bạn bị đề nghị xử lý kỷ luật do tái phạm",
          "Bạn có "
              + count
              + " lỗi chậm đóng điện nước trong "
              + policy.disciplineWindowMonths()
              + " tháng gần nhất. BQL sẽ xem xét kỷ luật.");
      notifier.notifyStaff(
          b,
          "STAFF_REPEAT:" + studentId,
          "Đề nghị kỷ luật sinh viên tái phạm",
          directory.name(studentId)
              + " có "
              + count
              + " lỗi chậm đóng điện nước trong "
              + policy.disciplineWindowMonths()
              + " tháng (phòng "
              + b.getRoomCode()
              + ").");
    }
  }

  /** Danh sách đề nghị cho BQL, lọc theo trạng thái nếu có. */
  public List<Discipline> search(DisciplineSearch req) {
    current.requireStaff();
    return proposals.findAllByOrderByCreatedAtDesc().stream()
        .filter(p -> req == null || req.status() == null || p.getStatus() == req.status())
        .map(this::dto)
        .toList();
  }

  /** BQL đánh dấu đã xử lý một đề nghị, kèm ghi chú cách xử lý. */
  public Discipline handle(DisciplineHandle req) {
    current.requireStaff();
    var p =
        proposals
            .findById(req.id())
            .orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy đề nghị kỷ luật"));
    if (p.getStatus() == DisciplineStatus.HANDLED)
      throw new ApiException(HttpStatus.CONFLICT, "Đề nghị này đã được xử lý");
    p.setStatus(DisciplineStatus.HANDLED);
    p.setHandledAt(Instant.now());
    p.setHandledBy(references.user(current.getCurrentUserId()));
    p.setHandledNote(req.note().trim());
    notifier.audit("HANDLE_ROOM_UTILITY_DISCIPLINE", p.getId(), Map.of("note", p.getHandledNote()));
    return dto(p);
  }

  /** Đề xuất kỷ luật mới cho sinh viên với lý do và số lần vi phạm. */
  private RoomUtilityDisciplineProposal proposal(
      RoomUtilityBill b, String studentId, DisciplineReason reason, Integer count, Instant now) {
    var p = new RoomUtilityDisciplineProposal();
    p.setId(UUID.randomUUID().toString());
    p.setBill(b);
    p.setRoom(references.room(b.roomId()));
    p.setRoomCode(b.getRoomCode());
    p.setStudent(references.student(studentId));
    p.setReason(reason);
    p.setViolationCount(count);
    p.setStatus(DisciplineStatus.OPEN);
    p.setCreatedAt(now);
    return p;
  }

  /** Đề xuất kỷ luật trả về. */
  private Discipline dto(RoomUtilityDisciplineProposal p) {
    return new Discipline(
        p.getId(),
        p.billId(),
        p.roomId(),
        p.getRoomCode(),
        p.studentId(),
        p.studentId() == null ? null : directory.name(p.studentId()),
        directory.studentCode(p.studentId()),
        p.getReason(),
        p.getViolationCount(),
        p.getStatus(),
        p.getCreatedAt(),
        p.getHandledAt(),
        p.handledById() == null ? null : directory.name(p.handledById()),
        p.getHandledNote());
  }
}
