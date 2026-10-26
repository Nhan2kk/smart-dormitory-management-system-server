package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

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

  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "bill_id", nullable = true, columnDefinition = "varchar(36)",
          foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private RoomUtilityBill bill;

  private boolean reminder;
  private Instant createdAt;
  private Instant deliveredAt;

    public String billId() {
        return bill == null ? null : bill.getId();
    }
}
