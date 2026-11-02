package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.HandoverAssetStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.HandoverIssueType;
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
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Đánh giá 1 tài sản bàn giao trong 1 biên bản nhận phòng — tái sử dụng Asset của module
 * Facilities (xem STUDENT_FLOWS_FE_INTEGRATION.md mục 4.4), chỉ lưu thêm trạng thái đánh giá của
 * riêng lần nhận phòng này. */
@Data
@Entity
@Table(name = "check_in_asset_evaluations")
public class CheckInAssetEvaluation {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "check_in_record_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private CheckInRecord checkInRecord;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asset_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Asset asset;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private HandoverAssetStatus status = HandoverAssetStatus.UNCHECKED;

    @Enumerated(EnumType.STRING)
    @Column(name = "issue_type", length = 20)
    private HandoverIssueType issueType;

    @Column(columnDefinition = "TEXT")
    private String note;

    @ElementCollection
    @CollectionTable(
            name = "check_in_asset_evaluation_evidence",
            joinColumns = @JoinColumn(name = "evaluation_id"))
    @Column(name = "attachment_id", length = 36)
    private List<String> evidenceAttachmentIds = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** Trước khi lưu lần đầu: sinh id, ghi thời điểm tạo, ghi thời điểm cập nhật. */
    @PrePersist
    void onCreate() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        createdAt = now;
        updatedAt = now;
    }

    /** Trước khi cập nhật: ghi thời điểm cập nhật. */
    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
