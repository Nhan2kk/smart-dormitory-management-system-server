package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;

/**
 * Thành viên phòng báo trưởng phòng (người đại diện) đã thu tiền điện nước nhưng chưa đóng. Có báo
 * cáo trước mốc ghi lỗi thì chỉ trưởng phòng bị ghi lỗi, thay vì cả phòng.
 */
@Data
@Entity
@Table(
    name = "room_utility_report",
    uniqueConstraints = @UniqueConstraint(columnNames = {"billId", "reporterId"}))
public class RoomUtilityReport {
  @Id
  @Column(length = 36)
  private String id;

  @Column(nullable = false, length = 36)
  private String billId;

  @Column(nullable = false, length = 36)
  private String roomId;

  @Column(nullable = false, length = 36)
  private String reporterId;

  @Column(nullable = false, length = 36)
  private String representativeId;

  @Column(columnDefinition = "TEXT", nullable = false)
  private String content;

  private Instant createdAt;
}
