package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;

@Data
@Entity
@Table(name = "room_utility_schedule")
public class RoomUtilitySchedule {
  @Id private String id;
  private int closeDay;
  private int closeHour;
  private int paymentDays;
  private int dueHour;
  private boolean automaticIssue;
  private Instant effectiveFrom;

  // Ngưỡng cảnh báo/xử lý của kỳ thanh toán (null ở cấu hình cũ: dùng mặc định).
  private Integer warningHours;
  private Integer level2OverdueDays;
  private Integer violationOverdueDays;
  private Integer level3OverdueDays;
  private Integer level3OverdueCount;

  @Column(length = 36)
  private String createdBy;

  private Instant createdAt;
}
