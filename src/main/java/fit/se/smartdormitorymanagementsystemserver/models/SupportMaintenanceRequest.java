package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.CostResponsibility;
import fit.se.smartdormitorymanagementsystemserver.enums.IssueLocation;
import fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenanceIssueType;
import fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenancePriority;
import fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenanceSource;
import fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenanceStatus;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@Entity
@Table(name = "support_maintenance_requests")
public class SupportMaintenanceRequest {
    @Id
    @Column(length = 40, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, columnDefinition = "varchar(36)",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Student student;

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

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "issue_type", nullable = false, length = 20)
    private SupportMaintenanceIssueType issueType;

    @Enumerated(EnumType.STRING)
    @Column(name = "issue_location", nullable = false, length = 20)
    private IssueLocation issueLocation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SupportMaintenancePriority priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SupportMaintenanceStatus status = SupportMaintenanceStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "building_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Building building;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Room room;

    @Column(name = "submitted_at", nullable = false)
    private OffsetDateTime submittedAt;

    @ElementCollection
    @CollectionTable(
            name = "support_maintenance_request_attachments",
            joinColumns = @JoinColumn(name = "request_id"))
    @Column(name = "attachment_id", length = 36)
    private List<String> attachmentIds = new ArrayList<>();

    @Column(name = "processed_note", columnDefinition = "TEXT")
    private String processedNote;

    @Column(name = "processed_by", length = 100)
    private String processedBy;

    @Column(name = "processed_at")
    private OffsetDateTime processedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SupportMaintenanceSource source = SupportMaintenanceSource.STUDENT_SUBMITTED;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "origin_check_in_asset_id", nullable = true, columnDefinition = "varchar(36)",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    /** Asset recorded when check-in created this maintenance request. */
    private Asset originCheckInAsset;

    @Column(name = "received_at")
    private OffsetDateTime receivedAt;

    @Column(name = "repaired_at")
    private OffsetDateTime repairedAt;

    @Column(name = "cost_amount", precision = 14, scale = 2)
    private BigDecimal costAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "cost_responsibility", length = 20)
    private CostResponsibility costResponsibility;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "bill_id", nullable = true, columnDefinition = "varchar(40)",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Bill bill;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @Column(name = "completed_by", length = 100)
    private String completedBy;

    @Column(name = "student_feedback_at")
    private OffsetDateTime studentFeedbackAt;

    @Column(name = "student_feedback_note", columnDefinition = "TEXT")
    private String studentFeedbackNote;

    @ElementCollection
    @CollectionTable(
            name = "support_maintenance_request_feedback_attachments",
            joinColumns = @JoinColumn(name = "request_id"))
    @Column(name = "attachment_id", length = 36)
    private List<String> studentFeedbackAttachmentIds = new ArrayList<>();

    @Column(name = "reopen_count", nullable = false)
    private int reopenCount = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    void onCreate() {
        if (id == null || id.isBlank()) {
            String prefix = source == SupportMaintenanceSource.CHECK_IN ? "YCBT-CI-" : "YCBT-";
            id = prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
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

    public String studentId() {
        return student == null ? null : student.getId();
    }

    public String billId() {
        return bill == null ? null : bill.getId();
    }

    public String originCheckInAssetId() {
        return originCheckInAsset == null ? null : originCheckInAsset.getId();
    }
}
