package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.DisciplineReason;
import fit.se.smartdormitorymanagementsystemserver.enums.DisciplineStatus;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;

/**
 * Đề nghị kỷ luật do hệ thống tạo để BQL xem xét. Hệ thống không tự kỷ luật hay chấm dứt hợp đồng:
 * BQL xử lý ngoài hệ thống rồi đánh dấu "Đã xử lý" kèm ghi chú.
 *
 * <ul>
 *   <li>OVERDUE_TOO_LONG: gắn với phòng, {@link #studentId} = null.
 *   <li>REPEATED_VIOLATIONS: gắn với một sinh viên, {@link #violationCount} = số lỗi đã đếm.
 * </ul>
 */
@Data
@Entity
@Table(
    name = "room_utility_discipline_proposal",
    uniqueConstraints = @UniqueConstraint(columnNames = {"billId", "studentId", "reason"}))
public class RoomUtilityDisciplineProposal {
  @Id
  @Column(length = 36)
  private String id;

  /** Hóa đơn làm phát sinh đề nghị. */
  @Column(nullable = false, length = 36)
  private String billId;

  @Column(nullable = false, length = 36)
  private String roomId;

  @Column(nullable = false, length = 30)
  private String roomCode;

  /** Sinh viên bị đề nghị (null nếu đề nghị theo phòng). */
  @Column(length = 36)
  private String studentId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private DisciplineReason reason;

  /** Số lỗi còn hiệu lực trong khoảng xét (chỉ với REPEATED_VIOLATIONS). */
  private Integer violationCount;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private DisciplineStatus status;

  private Instant createdAt;

  @Column(length = 36)
  private String handledBy;

  private Instant handledAt;

  @Column(columnDefinition = "TEXT")
  private String handledNote;
}
