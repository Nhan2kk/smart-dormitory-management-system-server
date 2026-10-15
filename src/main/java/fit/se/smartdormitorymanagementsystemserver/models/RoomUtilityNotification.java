package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;

@Data
@Entity
@Table(name = "room_utility_notification")
public class RoomUtilityNotification {
  @Id
  @Column(length = 160)
  private String id;

  @Column(columnDefinition = "TEXT", nullable = false)
  private String recipientIds;

  @Column(nullable = false)
  private String title;

  @Column(columnDefinition = "TEXT", nullable = false)
  private String content;

  @Column(nullable = false)
  private String targetPath;

  @Column(length = 36)
  private String billId;

  private boolean reminder;
  private Instant createdAt;
  private Instant deliveredAt;
}
