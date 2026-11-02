package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.CostResponsibility;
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
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Kết quả BQL kiểm tra 1 tài sản của phòng khi duyệt yêu cầu trả phòng — nếu có hư hao thì kèm chi phí
 * đền bù và bên chịu trách nhiệm (giống RoomTransferAssetEvaluation của luồng chuyển phòng). */
@Data
@Entity
@Table(name = "room_checkout_asset_evaluations")
public class RoomCheckoutAssetEvaluation {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_checkout_request_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private RoomCheckoutRequest roomCheckoutRequest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asset_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Asset asset;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private HandoverAssetStatus status = HandoverAssetStatus.OK;

    @Enumerated(EnumType.STRING)
    @Column(name = "issue_type", length = 20)
    private HandoverIssueType issueType;

    @Column(columnDefinition = "TEXT")
    private String note;

    @ElementCollection
    @CollectionTable(
            name = "room_checkout_asset_evaluation_evidence",
            joinColumns = @JoinColumn(name = "evaluation_id"))
    @Column(name = "attachment_id", length = 36)
    private List<String> evidenceAttachmentIds = new ArrayList<>();

    @Column(name = "cost_amount", precision = 14, scale = 2)
    private BigDecimal costAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "cost_responsibility", length = 20)
    private CostResponsibility costResponsibility;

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
