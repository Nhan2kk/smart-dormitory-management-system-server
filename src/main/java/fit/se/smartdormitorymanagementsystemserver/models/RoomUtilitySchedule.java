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

  @Column(length = 36)
  private String createdBy;

  private Instant createdAt;
}
