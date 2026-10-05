package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentVerdict;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "iot_incidents")
public class IotIncident {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @Column(name = "event_id", nullable = false, unique = true, length = 100)
    private String eventId;

    @Column(name = "device_id", nullable = false, length = 50)
    private String deviceId;

    @Column(name = "room_code", nullable = false, length = 30)
    private String roomCode;

    @Column(name = "room_id", length = 36)
    private String roomId;

    @Column(name = "data_source", nullable = false, length = 20)
    @Builder.Default
    private String dataSource = "REAL";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private IotIncidentType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IotIncidentSeverity severity;

    @Column(name = "risk_score", nullable = false)
    private Double riskScore;

    @Column(name = "rule_risk")
    private Double ruleRisk;

    @Column(name = "ml_electric_risk")
    private Double mlElectricRisk;

    @Column(name = "ml_water_risk")
    private Double mlWaterRisk;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private IotIncidentStatus status = IotIncidentStatus.OPEN;

    @Column(name = "first_detected_at", nullable = false)
    private OffsetDateTime firstDetectedAt;

    @Column(name = "last_detected_at", nullable = false)
    private OffsetDateTime lastDetectedAt;

    @Column(name = "occurrence_count", nullable = false)
    @Builder.Default
    private int occurrenceCount = 1;

    @Column(name = "reading_ids", columnDefinition = "TEXT")
    private String readingIdsJson;

    @Column(name = "reasons", columnDefinition = "TEXT")
    private String reasonsJson;

    @Column(name = "model_version", length = 50)
    private String modelVersion;

    @Column(name = "notification_status", length = 30)
    @Builder.Default
    private String notificationStatus = "PENDING";

    @Column(name = "acknowledged_by", length = 36)
    private String acknowledgedBy;

    @Column(name = "acknowledged_at")
    private OffsetDateTime acknowledgedAt;

    @Column(name = "resolved_by", length = 36)
    private String resolvedBy;

    @Column(name = "resolved_at")
    private OffsetDateTime resolvedAt;

    @Column(name = "resolution_note", columnDefinition = "TEXT")
    private String resolutionNote;

    /** Kết luận khi đóng sự cố: sự cố thật / báo nhầm / không xác định. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private IotIncidentVerdict verdict;

    @Column(name = "verdict_by", length = 36)
    private String verdictBy;

    @Column(name = "verdict_at")
    private OffsetDateTime verdictAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
        if (firstDetectedAt == null) {
            firstDetectedAt = now;
        }
        if (lastDetectedAt == null) {
            lastDetectedAt = now;
        }
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
