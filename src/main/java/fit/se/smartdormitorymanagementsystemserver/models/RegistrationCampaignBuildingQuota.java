package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/** Số chỗ đợt đăng ký mở tại một tòa (chỉ dùng khi đợt chọn phạm vi SELECTED_BUILDINGS). */
@Getter
@Setter
@Entity
@Table(
        name = "registration_campaign_building_quotas",
        uniqueConstraints = @UniqueConstraint(columnNames = {"campaign_id", "building_id"}))
/** Chỉ tiêu theo tòa của đợt đăng ký. */
public class RegistrationCampaignBuildingQuota {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "campaign_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private RegistrationCampaign campaign;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "building_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Building building;

    @Column(nullable = false)
    private int quota;

    /** Trước khi lưu lần đầu: sinh id. */
    @PrePersist
    void onCreate() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
