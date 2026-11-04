package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.BuildingStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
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

/** Tòa nhà (bảng buildings). */
@Data
@Entity
@org.hibernate.annotations.BatchSize(size = 50)
@Table(name = "buildings")
public class Building {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @Column(nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private BuildingStatus status = BuildingStatus.ACTIVE;

    @Column(name = "base_room_price", nullable = false, precision = 14, scale = 2)
    private BigDecimal baseRoomPrice;

    /** Thời điểm giá tòa thay đổi giá trị lần cuối (không đổi khi sửa trường khác hoặc lưu lại cùng giá). */
    @Column(name = "price_updated_at")
    private OffsetDateTime priceUpdatedAt;

    /** Tòa chỉ dành cho nam/nữ (áp cho mọi tầng và là mặc định của tầng tạo mới); null = phân khu theo từng tầng. */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Gender gender;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** Inverse side of Floor.building; ownership and writes remain on the child. */
    @OneToMany(mappedBy = "building", fetch = FetchType.LAZY)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<Floor> floors = new ArrayList<>();

    /** Trước khi lưu lần đầu: sinh id, ghi thời điểm tạo, ghi thời điểm cập nhật. */
    @PrePersist
    void onCreate() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        createdAt = now;
        updatedAt = now;
        if (priceUpdatedAt == null) {
            priceUpdatedAt = now;
        }
    }

    /** Trước khi cập nhật: ghi thời điểm cập nhật. */
    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
