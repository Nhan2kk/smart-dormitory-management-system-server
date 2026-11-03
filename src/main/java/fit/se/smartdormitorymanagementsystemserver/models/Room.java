package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Phòng (bảng rooms). */
@Data
@Entity
@org.hibernate.annotations.BatchSize(size = 50)
@Table(name = "rooms")
public class Room {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    /** Compatibility column for existing FK/schema and rollback; reads use floor.building. */
    @Column(name = "building_id", nullable = false, length = 36)
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private String legacyBuildingId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "floor_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Floor floor;

    @Column(length = 100)
    private String type;

    @Column(precision = 10, scale = 2)
    private BigDecimal area;

    @Column(nullable = false)
    private int capacity;

    @Column(name = "has_bunk_beds", nullable = false)
    private boolean hasBunkBeds;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private RoomStatus status = RoomStatus.EMPTY;

    @Column(precision = 14, scale = 2)
    private BigDecimal price;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @OneToMany(mappedBy = "room", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("code ASC")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<Bed> beds = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** Trước khi lưu lần đầu: sinh id, ghi thời điểm tạo, ghi thời điểm cập nhật. */
    @PrePersist
    void onCreate() {
        syncLegacyBuildingId();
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
        syncLegacyBuildingId();
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
    /** Current building is determined by the room's floor, not a second association. */
    public Building getBuilding() {
        return floor == null ? null : floor.getBuilding();
    }

    public void setFloor(Floor floor) {
        this.floor = floor;
        syncLegacyBuildingId();
    }

    private void syncLegacyBuildingId() {
        Building building = getBuilding();
        legacyBuildingId = building == null ? null : building.getId();
    }
}
