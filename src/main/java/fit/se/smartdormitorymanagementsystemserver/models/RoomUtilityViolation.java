package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Data;

/** Lỗi vi phạm nội quy tài chính (chậm đóng điện nước) ghi vào hồ sơ sinh viên; giữ lại kể cả khi đã đóng. */
@Data
@Entity
@Table(
    name = "room_utility_violation",
    uniqueConstraints = @UniqueConstraint(columnNames = {"billId", "studentId"}))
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

  // ROOM_UNPAID: cả phòng không đóng; REPRESENTATIVE_COLLECTED: trưởng phòng đã thu nhưng không đóng.
  @Column(nullable = false, length = 30)
  private String reason;

  @Column(precision = 19, scale = 0, nullable = false)
  private BigDecimal amount;

  private int overdueDays;
  private Instant createdAt;
}
