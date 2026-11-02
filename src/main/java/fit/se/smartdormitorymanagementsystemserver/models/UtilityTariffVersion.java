package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/** Phiên bản biểu giá điện/nước (bảng utility_tariff_version). */
@Entity
@Table(name = "utility_tariff_version", indexes = @Index(name = "idx_utility_tariff_lookup", columnList = "commodity,effective_from,status"))
@Getter @Setter
public class UtilityTariffVersion {
    @Id @Column(length = 36) private String id;
    @Column(nullable = false, length = 20) private String commodity;
    @Column(name = "pricing_mode", nullable = false, length = 30) private String pricingMode;
    @Column(name = "effective_from", nullable = false) private LocalDate effectiveFrom;
    @Column(name = "effective_to") private LocalDate effectiveTo;
    @Column(nullable = false, length = 20) private String status;
    @Version private long version;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id", columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User creator;

    /** Original actor label remains a historical snapshot, even if the account no longer exists. */
    @Column(name = "created_by", length = 100)
    private String createdBy;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "activated_by_user_id", columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User activator;

    /** Original actor label remains a historical snapshot, even if the account no longer exists. */
    @Column(name = "activated_by", length = 100)
    private String activatedBy;
    @Column(name = "created_at", nullable = false) private OffsetDateTime createdAt;
    @Column(name = "updated_at", nullable = false) private OffsetDateTime updatedAt;
    @Column(name = "activated_at") private OffsetDateTime activatedAt;
    @OneToMany(mappedBy = "tariff", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("ordinal ASC")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<UtilityTariffTier> tiers = new ArrayList<>();

    @PrePersist void initialize() {
        if (!"ACTIVE".equals(status) && !"SCHEDULED".equals(status))
            throw new IllegalStateException("Cấu hình giá phải được công bố khi lưu");
        if (id == null) id = UUID.randomUUID().toString();
        if (createdAt == null) createdAt = OffsetDateTime.now();
        updatedAt = createdAt;
    }
    /** Trước khi cập nhật: ghi thời điểm cập nhật. */
    @PreUpdate
    void touch() {
        updatedAt = OffsetDateTime.now();
    }

    /** Id người tạo (đọc từ quan hệ, không nạp entity). */
    public String createdById() {
        return creator == null ? null : creator.getId();
    }

    /** Id người kích hoạt (đọc từ quan hệ, không nạp entity). */
    public String activatedById() {
        return activator == null ? null : activator.getId();
    }

    /** Gán người tạo phiên bản biểu giá. */
    public void setCreator(User actor) {
        this.creator = actor;
    }

    /** Gán người kích hoạt phiên bản biểu giá. */
    public void setActivator(User actor) {
        this.activator = actor;
    }
}
