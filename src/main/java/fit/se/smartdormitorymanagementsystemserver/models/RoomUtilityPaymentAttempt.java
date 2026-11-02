package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Lượt thanh toán hóa đơn điện nước (bảng room_utility_payment_attempt). */
@Data
@Entity
@Table(name = "room_utility_payment_attempt")
public class RoomUtilityPaymentAttempt {
  @Id
  @Column(length = 36)
  private String id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "bill_id", nullable = false, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private RoomUtilityBill bill;

  @Column(nullable = false, unique = true, length = 20)
  private String paymentCode;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "student_id", nullable = false, columnDefinition = "varchar(36)")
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
  @JoinColumn(name = "transaction_id", nullable = true)
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private SepayTransaction transaction;

    /** Id hóa đơn (đọc từ quan hệ, không nạp entity). */
    public String billId() {
        return bill == null ? null : bill.getId();
    }

    /** Id sinh viên (đọc từ quan hệ, không nạp entity). */
    public String studentId() {
        return student == null ? null : student.getId();
    }

    /** Id giao dịch SePay (đọc từ quan hệ, không nạp entity). */
    public Long transactionId() {
        return transaction == null ? null : transaction.getId();
    }
}
