package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignPaymentMode;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignPublicationStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignScopeType;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignSemester;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "registration_campaigns")
public class RegistrationCampaign {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(name = "academic_year", length = 20)
    private String academicYear;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private RegistrationCampaignSemester semester;

    @Column(name = "registration_start")
    private OffsetDateTime registrationStart;

    @Column(name = "registration_end")
    private OffsetDateTime registrationEnd;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", length = 30)
    private RegistrationCampaignPaymentMode paymentMode;

    @Column(name = "payment_window_minutes")
    private Integer paymentWindowMinutes;

    @Column(name = "payment_deadline")
    private OffsetDateTime paymentDeadline;

    @Column(name = "check_in_start")
    private OffsetDateTime checkInStart;

    @Column(name = "check_in_end")
    private OffsetDateTime checkInEnd;

    @Column(name = "check_in_instructions", columnDefinition = "TEXT")
    private String checkInInstructions;

    @Column(name = "stay_start")
    private LocalDate stayStart;

    @Column(name = "stay_end")
    private LocalDate stayEnd;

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
    private List<Building> selectedBuildings = new ArrayList<>();

    @OneToMany(mappedBy = "campaign", fetch = FetchType.LAZY)
    @OrderBy("registrationStart ASC")
    private List<RegistrationCampaignAudience> audiences = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(name = "publication_status", nullable = false, length = 20)
    private RegistrationCampaignPublicationStatus publicationStatus = RegistrationCampaignPublicationStatus.DRAFT;

    @Column(name = "published_at")
    private OffsetDateTime publishedAt;

    @Column(name = "closed_early_at")
    private OffsetDateTime closedEarlyAt;

    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;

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

    @PrePersist
    void onCreate() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
