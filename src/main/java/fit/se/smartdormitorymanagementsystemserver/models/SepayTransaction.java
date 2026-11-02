package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.SepayReviewReason;
import fit.se.smartdormitorymanagementsystemserver.enums.SepayTransactionStatus;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Giao dịch chuyển khoản SePay (bảng sepay_transactions). */
@Data
@Entity
@Table(name = "sepay_transactions")
public class SepayTransaction {
    @Id private Long id;
    private String gateway;
    @Column(name = "account_number") private String accountNumber;
    @Column(name = "sub_account") private String subAccount;
    private String code;
    @Column(columnDefinition = "TEXT") private String content;
    @Column(name = "reference_code") private String referenceCode;
    @Column(columnDefinition = "TEXT") private String description;
    @Column(name = "transfer_type", length = 5) private String transferType;
    @Column(name = "transfer_amount") private Long transferAmount;
    @Column(name = "transaction_date") private OffsetDateTime transactionDate;
    @Column(name = "raw_payload", columnDefinition = "TEXT", nullable = false) private String rawPayload;
    @Enumerated(EnumType.STRING) @Column(name = "processing_status", length = 30, nullable = false)
    private SepayTransactionStatus processingStatus;
    @Enumerated(EnumType.STRING) @Column(name = "review_reason", length = 50)
    private SepayReviewReason reviewReason;
    @Column(name = "attempt_id", length = 40) private String attemptId;
    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "registration_id", nullable = true, columnDefinition = "varchar(40)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Registration registration;
    /** Hoá đơn được trả bằng giao dịch này; null khi giao dịch trả phí đăng ký KTX. */
    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "bill_id", nullable = true, columnDefinition = "varchar(40)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Bill bill;
    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "room_utility_bill_id", nullable = true, columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private RoomUtilityBill roomUtilityBill;
    @Column(name = "received_at", nullable = false) private OffsetDateTime receivedAt;
    @Column(name = "resolved_by") private String resolvedBy;
    @Column(name = "resolved_at") private OffsetDateTime resolvedAt;
    @Column(name = "resolution_note", columnDefinition = "TEXT") private String resolutionNote;
    @PrePersist void create() { if (receivedAt == null) receivedAt = OffsetDateTime.now(ZoneOffset.UTC); }

    /** Id đơn đăng ký (đọc từ quan hệ, không nạp entity). */
    public String registrationId() {
        return registration == null ? null : registration.getId();
    }

    /** Id hóa đơn (đọc từ quan hệ, không nạp entity). */
    public String billId() {
        return bill == null ? null : bill.getId();
    }

    /** Id hóa đơn điện nước (đọc từ quan hệ, không nạp entity). */
    public String roomUtilityBillId() {
        return roomUtilityBill == null ? null : roomUtilityBill.getId();
    }
}
