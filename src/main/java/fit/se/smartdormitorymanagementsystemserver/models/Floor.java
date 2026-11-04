package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.FloorStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.enums.PriceSource;
import jakarta.persistence.Column;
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
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Tầng (bảng floors). */
@Data
@Entity
@org.hibernate.annotations.BatchSize(size = 50)
@Table(name = "floors")
public class Floor {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 20)
    private String symbol;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "building_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Building building;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private FloorStatus status = FloorStatus.ACTIVE;

    @Column(length = 50)
    private String template;

    /** Tầng dành cho nam hoặc nữ; null = chưa phân khu (không giới hạn giới tính). */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Gender gender;

    /** Giá phòng đang áp dụng cho tầng (theo tòa hoặc giá riêng của tầng, xem priceSource). */
    @Column(name = "base_room_price", precision = 14, scale = 2)
    private BigDecimal baseRoomPrice;

    /** Cấp đặt ra giá hiện tại: BUILDING (theo tòa) hoặc FLOOR (giá riêng của tầng). */
    @Enumerated(EnumType.STRING)
    @Column(name = "price_source", length = 20)
    private PriceSource priceSource;

    /** Thời điểm giá tầng thay đổi giá trị lần cuối (do sửa tầng hoặc do giá tòa áp xuống). */
    @Column(name = "price_updated_at")
    private OffsetDateTime priceUpdatedAt;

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
