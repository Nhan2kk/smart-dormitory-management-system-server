package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Data;

@Data
@Entity
@Table(
    name = "room_utility_bill",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uq_room_utility_period",
            columnNames = {"room_id", "period_from", "period_to"}),
    indexes = {
      @Index(name = "idx_room_utility_due", columnList = "status,due_at"),
      @Index(name = "idx_room_utility_history", columnList = "room_id,period_to")
    })
public class RoomUtilityBill {
  @Id
  @Column(length = 36)
  private String id;

  @Column(nullable = false, length = 36)
  private String roomId;

  @Column(nullable = false)
  private String roomCode;

  @Column(nullable = false)
  private Instant periodFrom;

  @Column(nullable = false)
  private Instant periodTo;

  @Column(nullable = false)
  private Instant dueAt;

  @Column(nullable = false)
  private Instant issuedAt;

  @Column(length = 36)
  private String representativeId;

  @Column(columnDefinition = "TEXT", nullable = false)
  private String memberIds;

  @Column(precision = 19, scale = 6)
  private BigDecimal electricityKwh;

  @Column(precision = 19, scale = 6)
  private BigDecimal waterM3;

  @Column(precision = 19, scale = 0, nullable = false)
  private BigDecimal amount;

  @Column(columnDefinition = "TEXT")
  private String pricingSnapshot;

  @Column(nullable = false)
  private String status;

  private boolean finalSettlement;
  private Instant paidAt;
  private Long sepayTransactionId;

  @Column(length = 36)
  private String paidBy;

  private Instant dayReminderAt;
  private Instant minuteReminderAt;
  private Instant dueReminderAt;
  private Instant overdueNotifiedAt;
  @Version private long version;
}
