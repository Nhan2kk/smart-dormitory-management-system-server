package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentType;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentVerdict;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/** Sự cố IoT (bảng iot_incidents). */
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

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "room_id", nullable = true, columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Room room;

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

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "acknowledged_by", nullable = true, columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User acknowledgedBy;

    @Column(name = "acknowledged_at")
    private OffsetDateTime acknowledgedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "resolved_by", nullable = true, columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User resolvedBy;

    @Column(name = "resolved_at")
    private OffsetDateTime resolvedAt;

    @Column(name = "resolution_note", columnDefinition = "TEXT")
    private String resolutionNote;

    /** Kết luận khi đóng sự cố: sự cố thật / báo nhầm / không xác định. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private IotIncidentVerdict verdict;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "verdict_by", nullable = true, columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User verdictBy;

    @Column(name = "verdict_at")
    private OffsetDateTime verdictAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** Trước khi lưu lần đầu: sinh id, ghi thời điểm tạo, ghi thời điểm cập nhật. */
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

    /** Trước khi cập nhật: ghi thời điểm cập nhật. */
    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    /** Id phòng (đọc từ quan hệ, không nạp entity). */
    public String roomId() {
        return room == null ? null : room.getId();
    }

    /** Id người tiếp nhận (đọc từ quan hệ, không nạp entity). */
    public String acknowledgedById() {
        return acknowledgedBy == null ? null : acknowledgedBy.getId();
    }

    /** Id người giải quyết (đọc từ quan hệ, không nạp entity). */
    public String resolvedById() {
        return resolvedBy == null ? null : resolvedBy.getId();
    }

    /** Họ tên người giải quyết để hiển thị (thiếu họ tên thì dùng tên đăng nhập). */
    public String resolvedByName() {
        if (resolvedBy == null) return null;
        String name = resolvedBy.getFullName();
        return name != null && !name.isBlank() ? name : resolvedBy.getUsername();
    }

    /** Id người kết luận (đọc từ quan hệ, không nạp entity). */
    public String verdictById() {
        return verdictBy == null ? null : verdictBy.getId();
    }
}
