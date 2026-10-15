package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.SepayReviewReason;
import fit.se.smartdormitorymanagementsystemserver.enums.SepayTransactionStatus;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import lombok.Data;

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
    @Column(name = "registration_id", length = 40) private String registrationId;
    /** Hoá đơn được trả bằng giao dịch này; null khi giao dịch trả phí đăng ký KTX. */
    @Column(name = "bill_id", length = 40) private String billId;
    @Column(name = "room_utility_bill_id", length = 36) private String roomUtilityBillId;
    @Column(name = "received_at", nullable = false) private OffsetDateTime receivedAt;
    @Column(name = "resolved_by") private String resolvedBy;
    @Column(name = "resolved_at") private OffsetDateTime resolvedAt;
    @Column(name = "resolution_note", columnDefinition = "TEXT") private String resolutionNote;
    @PrePersist void create() { if (receivedAt == null) receivedAt = OffsetDateTime.now(ZoneOffset.UTC); }
}
