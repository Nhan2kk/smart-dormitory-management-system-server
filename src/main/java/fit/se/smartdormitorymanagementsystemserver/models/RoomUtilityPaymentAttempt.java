package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@Entity
@Table(name = "room_utility_payment_attempt")
public class RoomUtilityPaymentAttempt {
  @Id
  @Column(length = 36)
  private String id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "bill_id", nullable = false, columnDefinition = "varchar(36)",
          foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private RoomUtilityBill bill;

  @Column(nullable = false, unique = true, length = 20)
  private String paymentCode;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "student_id", nullable = false, columnDefinition = "varchar(36)",
          foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Student student;

  private long amountVnd;

  @Column(nullable = false)
  private String status;

  private Instant expiresAt;
  private Instant createdAt;
  private Instant paidAt;
  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "transaction_id", nullable = true,
          foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private SepayTransaction transaction;

    public String billId() {
        return bill == null ? null : bill.getId();
    }

    public String studentId() {
        return student == null ? null : student.getId();
    }

    public Long transactionId() {
        return transaction == null ? null : transaction.getId();
    }
}
