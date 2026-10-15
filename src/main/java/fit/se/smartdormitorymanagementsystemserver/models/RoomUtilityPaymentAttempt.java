package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;

@Data
@Entity
@Table(name = "room_utility_payment_attempt")
public class RoomUtilityPaymentAttempt {
  @Id
  @Column(length = 36)
  private String id;

  @Column(nullable = false, length = 36)
  private String billId;

  @Column(nullable = false, unique = true, length = 20)
  private String paymentCode;

  @Column(nullable = false, length = 36)
  private String studentId;

  private long amountVnd;

  @Column(nullable = false)
  private String status;

  private Instant expiresAt;
  private Instant createdAt;
  private Instant paidAt;
  private Long transactionId;
}
