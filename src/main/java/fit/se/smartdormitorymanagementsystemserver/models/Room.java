package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.PriceSource;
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
import lombok.Data;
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

    /** Giá tháng đang áp dụng (theo tòa, theo tầng hoặc giá riêng của phòng, xem priceSource). */
    @Column(precision = 14, scale = 2)
    private BigDecimal price;

    /** Cấp đặt ra giá hiện tại: BUILDING, FLOOR hoặc ROOM (giá riêng của phòng). */
    @Enumerated(EnumType.STRING)
    @Column(name = "price_source", length = 20)
    private PriceSource priceSource;

    /** Thời điểm giá phòng thay đổi giá trị lần cuối (do sửa phòng hoặc do giá tòa/tầng áp xuống). */
    @Column(name = "price_updated_at")
    private OffsetDateTime priceUpdatedAt;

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
    /** Current building is determined by the room's floor, not a second association. */
    public Building getBuilding() {
        return floor == null ? null : floor.getBuilding();
    }

}
