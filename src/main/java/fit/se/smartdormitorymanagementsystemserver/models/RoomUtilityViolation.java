package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.ViolationReason;
import fit.se.smartdormitorymanagementsystemserver.enums.ViolationStatus;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Data;

/**
 * Lỗi vi phạm nội quy tài chính (chậm đóng điện nước) của MỘT sinh viên. Hóa đơn tính theo phòng,
 * nhưng mỗi người bị ghi lỗi có một dòng riêng, nhờ đó đếm được tái phạm theo từng sinh viên. Lỗi
 * được giữ lại kể cả khi phòng đã đóng tiền; chỉ BQL thu hồi được.
 */
@Data
@Entity
@Table(
    name = "room_utility_violation",
    uniqueConstraints = @UniqueConstraint(columnNames = {"billId", "studentId"}),
    indexes =
        @Index(name = "idx_room_utility_violation_repeat", columnList = "student_id,created_at"))
public class RoomUtilityViolation {
  @Id
  @Column(length = 36)
  private String id;

  @Column(nullable = false, length = 36)
  private String billId;

  @Column(nullable = false, length = 36)
  private String roomId;

  @Column(nullable = false, length = 30)
  private String roomCode;

  @Column(nullable = false, length = 36)
  private String studentId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private ViolationReason reason;

  /** Tổng tiền hóa đơn phòng lúc ghi lỗi. */
  @Column(precision = 19, scale = 0, nullable = false)
  private BigDecimal amount;

  /** Số ngày quá hạn lúc ghi lỗi. */
  private int overdueDays;

  private Instant createdAt;

  /** Báo cáo dẫn tới lỗi này (null nếu ghi lỗi cả phòng). */
  @Column(length = 36)
  private String reportId;

  /** Null ở dữ liệu cũ = ACTIVE. */
  @Enumerated(EnumType.STRING)
  @Column(length = 20)
  private ViolationStatus status;

  @Column(length = 36)
  private String revokedBy;

  private Instant revokedAt;

  @Column(columnDefinition = "TEXT")
  private String revokeReason;

  /** Trạng thái, kể cả dữ liệu cũ. */
  public ViolationStatus currentStatus() {
    return status == null ? ViolationStatus.ACTIVE : status;
  }
}
