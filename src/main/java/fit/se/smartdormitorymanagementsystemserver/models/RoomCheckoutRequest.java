package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Data;

@Data
@Entity
@Table(name = "room_checkout_requests")
public class RoomCheckoutRequest {
    @Id
    @Column(length = 40, nullable = false, updatable = false)
    private String id;

    @Column(name = "student_id", nullable = false, length = 36)
    private String studentId;

    @Column(name = "student_code", length = 30)
    private String studentCode;

    @Column(name = "student_name", length = 150)
    private String studentName;

    @Column(length = 150)
    private String faculty;

    @Column(name = "class_name", length = 50)
    private String className;

    @Column(length = 20)
    private String phone;

    @Column(length = 150)
    private String email;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "building_id", nullable = false)
    private Building building;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "floor_id")
    private Floor floor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bed_id", nullable = false)
    private Bed bed;

    @Column(name = "submitted_at", nullable = false)
    private OffsetDateTime submittedAt;

    @Column(name = "expected_checkout_date", nullable = false)
    private LocalDate expectedCheckoutDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RoomCheckoutStatus status = RoomCheckoutStatus.PENDING;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "student_note", length = 500)
    private String studentNote;

    @ElementCollection
    @CollectionTable(
            name = "room_checkout_request_attachments",
            joinColumns = @JoinColumn(name = "request_id"))
    @Column(name = "attachment_id", length = 36)
    private List<String> attachmentIds = new ArrayList<>();

    @Column(name = "processed_note", columnDefinition = "TEXT")
    private String processedNote;

    @Column(name = "processed_by", length = 100)
    private String processedBy;

    @Column(name = "processed_at")
    private OffsetDateTime processedAt;

    @Column(name = "deposit_amount", precision = 14, scale = 2)
    private BigDecimal depositAmount;

    @Column(name = "total_incurred_cost", precision = 14, scale = 2)
    private BigDecimal totalIncurredCost;

    @Column(name = "total_paid_cost", precision = 14, scale = 2)
    private BigDecimal totalPaidCost;

    @Column(name = "outstanding_debt", precision = 14, scale = 2)
    private BigDecimal outstandingDebt;

    @Column(name = "deposit_refund_amount", precision = 14, scale = 2)
    private BigDecimal depositRefundAmount;

    @Column(name = "remaining_debt_after_deposit", precision = 14, scale = 2)
    private BigDecimal remainingDebtAfterDeposit;

    @Column(name = "settled_at")
    private OffsetDateTime settledAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    void onCreate() {
        if (id == null || id.isBlank()) {
            id = "YCTP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (submittedAt == null) {
            submittedAt = now;
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
