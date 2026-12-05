package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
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
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/**
 * Giới tính riêng của một tầng trong một kỳ lưu trú (bảng stay_term_floor_genders). Tầng không có dòng của kỳ thì
 * kỳ đó dùng giới tính mặc định của tầng ({@link Floor#getGender()}). Khi kỳ bắt đầu, hệ thống chép giới tính này
 * sang tầng và ghi {@code appliedAt}.
 */
@Getter
@Setter
@Entity
@Table(name = "stay_term_floor_genders", uniqueConstraints = @UniqueConstraint(
        name = "uk_stay_term_floor_genders", columnNames = {"stay_term_id", "floor_id"}))
public class StayTermFloorGender {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stay_term_id", nullable = false)
    private StayTerm stayTerm;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "floor_id", nullable = false)
    private Floor floor;

    /** Nam/nữ trong kỳ; null = kỳ đó tầng không phân khu. */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Gender gender;

    /** Thời điểm đã chép sang giới tính hiện tại của tầng (kỳ đã bắt đầu); null = chưa. */
    @Column(name = "applied_at")
    private OffsetDateTime appliedAt;

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** Trước khi lưu lần đầu: sinh id, ghi thời điểm tạo và cập nhật. */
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
