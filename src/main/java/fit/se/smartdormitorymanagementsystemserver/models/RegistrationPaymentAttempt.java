package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.PaymentAttemptStatus;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Lượt thanh toán lệ phí đăng ký (bảng registration_payment_attempts). */
@Data
@Entity
@Table(name = "registration_payment_attempts", indexes = @Index(name = "idx_payment_attempt_registration", columnList = "registration_id"))
public class RegistrationPaymentAttempt {
    @Id @Column(length = 40) private String id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "registration_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Registration registration;
    @Column(name = "payment_code", length = 20, nullable = false, unique = true)
    private String paymentCode;
    @Column(name = "amount_vnd", nullable = false) private long amountVnd;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private PaymentAttemptStatus status = PaymentAttemptStatus.PENDING;
    @Column(name = "qr_expires_at", nullable = false) private OffsetDateTime qrExpiresAt;
    @Column(name = "paid_at") private OffsetDateTime paidAt;
    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "sepay_transaction_id", nullable = true)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private SepayTransaction sepayTransaction;
    @Column(name = "created_at", nullable = false, updatable = false) private OffsetDateTime createdAt;
    @Column(name = "updated_at", nullable = false) private OffsetDateTime updatedAt;

    @PrePersist void create() {
        if (id == null) id = UUID.randomUUID().toString();
        createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        updatedAt = createdAt;
    }
    @PreUpdate void update() { updatedAt = OffsetDateTime.now(ZoneOffset.UTC); }

    /** Id giao dịch SePay (đọc từ quan hệ, không nạp entity). */
    public Long sepayTransactionId() {
        return sepayTransaction == null ? null : sepayTransaction.getId();
    }
}
