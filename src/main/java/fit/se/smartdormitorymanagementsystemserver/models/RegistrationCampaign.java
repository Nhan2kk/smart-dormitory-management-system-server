package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignScopeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.SQLRestriction;

/**
 * Đợt đăng ký (bảng registration_campaigns). Đợt đã xóa chỉ bị đánh dấu {@code is_deleted}; {@link SQLRestriction}
 * loại các đợt đó khỏi mọi truy vấn JPA nên phần còn lại của hệ thống không bao giờ thấy chúng.
 */
@Getter
@Setter
@Entity
@Table(name = "registration_campaigns")
@SQLRestriction("is_deleted = false")
public class RegistrationCampaign {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(name = "registration_start")
    private OffsetDateTime registrationStart;

    @Column(name = "registration_end")
    private OffsetDateTime registrationEnd;

    /** Kỳ lưu trú mà đợt thuộc về (một kỳ có nhiều đợt). null với đợt cũ chưa gắn kỳ. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "stay_term_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private StayTerm stayTerm;

    /**
     * Ngày bắt đầu ở của đợt (= bắt đầu nhận phòng, bắt đầu tính tiền), nằm trong kỳ; mặc định = ngày đầu kỳ, đợt
     * tân sinh viên/bổ sung có thể bắt đầu muộn hơn. null với đợt cũ.
     */
    @Column(name = "stay_start_date")
    private LocalDate stayStartDate;

    /** Ngày kết thúc ở của đợt = ngày kết thúc kỳ lưu trú, tính là ngày ở. null với đợt cũ. */
    @Column(name = "stay_end_date")
    private LocalDate stayEndDate;

    /** Số tháng của kỳ (N) theo quy tắc 15 ngày, hệ thống tự tính. */
    @Column(name = "stay_months", precision = 4, scale = 1)
    private BigDecimal stayMonths;

    @Column(name = "check_in_instructions", columnDefinition = "TEXT")
    private String checkInInstructions;

    @Column(name = "total_quota")
    private Integer totalQuota;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope_type", nullable = false, length = 30)
    private RegistrationCampaignScopeType scopeType = RegistrationCampaignScopeType.ALL_BUILDINGS;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "registration_campaign_buildings",
            joinColumns = @JoinColumn(name = "campaign_id"),
            inverseJoinColumns = @JoinColumn(name = "building_id"))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<Building> selectedBuildings = new ArrayList<>();

    @OneToMany(mappedBy = "campaign", fetch = FetchType.LAZY)
    @OrderBy("registrationStart ASC")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<RegistrationCampaignAudience> audiences = new ArrayList<>();

    @Column(name = "closed_early_at")
    private OffsetDateTime closedEarlyAt;

    /** Đã xóa (xóa mềm): dòng vẫn còn trong DB nhưng không hiện và không chặn tạo đợt mới. */
    @Column(name = "is_deleted", nullable = false, columnDefinition = "boolean default false")
    private boolean deleted;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** Đợt theo kỳ lưu trú cố định (mô hình mới); false với đợt cũ chọn 6 tháng / 1 năm. */
    public boolean hasStayTerm() {
        return stayStartDate != null && stayEndDate != null;
    }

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
