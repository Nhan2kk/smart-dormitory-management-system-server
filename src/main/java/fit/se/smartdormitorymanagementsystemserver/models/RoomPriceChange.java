package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomPriceChangeStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Lịch sử điều chỉnh giá một loại phòng, kể cả lần đã lên lịch cho ngày hiệu lực tương lai. */
@Data
@Entity
@Table(
        name = "room_price_changes",
        indexes = @Index(name = "idx_room_price_changes_pending", columnList = "status,effective_from,created_at"))
public class RoomPriceChange {
    @Id
    @Column(length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_type_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private RoomType roomType;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal oldPrice;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal newPrice;

    @Column(nullable = false)
    private LocalDate effectiveFrom;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private RoomPriceChangeStatus status = RoomPriceChangeStatus.SCHEDULED;

    @Column(columnDefinition = "TEXT")
    private String reason;

    private Integer affectedRooms;

    @Column(nullable = false, length = 100)
    private String changedBy;

    @Column(nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    private OffsetDateTime appliedAt;

    @PrePersist
    void prePersist() {
        if (id == null) id = UUID.randomUUID().toString();
        createdAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
