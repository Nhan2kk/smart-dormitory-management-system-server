package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.PricingPeriod;
import fit.se.smartdormitorymanagementsystemserver.enums.ResidencyRecordType;
import jakarta.persistence.*;
import fit.se.smartdormitorymanagementsystemserver.models.embeddable.LocationSnapshot;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Hồ sơ lưu trú của sinh viên — trước khi triển khai 5 luồng tự phục vụ, resource này chưa tồn
 * tại trong backend (FE mới chỉ mock trang quản trị /records). Mỗi bản ghi là 1 sự kiện trong
 * vòng đời lưu trú: nhận phòng mới (NEW), chuyển phòng (ROOM_TRANSFER) hoặc trả phòng (CHECKOUT).
 * Vị trí lưu trú hiện tại của 1 sinh viên = bản ghi mới nhất theo effectiveDate mà recordType khác
 * CHECKOUT. */
@Data
@Entity
@Table(name = "residency_records")
public class ResidencyRecord {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Student student;

    /** Mã sinh viên (snapshot từ Student.studentCode tại thời điểm ghi nhận), theo cùng phong cách
     * denormalize với RoomTransferRequest/RoomCheckoutRequest/SupportMaintenanceRequest. */
    @Column(name = "student_code", length = 30)
    private String studentCode;

    /** Mã hồ sơ lưu trú hiển thị cho người dùng, dạng RSDyyyyMMdd + số thứ tự 3 chữ số tăng dần
     * từ 001, reset theo ngày (vd RSD20260910001). Khác với id (UUID nội bộ). */
    @Column(length = 20, unique = true)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(name = "record_type", nullable = false, length = 30)
    private ResidencyRecordType recordType;

    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "buildingId", column = @Column(name = "building_id", length = 36, nullable = true)),
        @AttributeOverride(name = "floorId", column = @Column(name = "floor_id", length = 36, nullable = true))
    })
    private LocationSnapshot locationSnapshot;

    @Column(name = "room_id", length = 36, nullable = true)
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private String legacyRoomId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bed_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Bed bed;

    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "buildingId", column = @Column(name = "old_building_id", length = 36, nullable = true)),
        @AttributeOverride(name = "floorId", column = @Column(name = "old_floor_id", length = 36, nullable = true))
    })
    private LocationSnapshot oldLocationSnapshot;

    @Column(name = "old_room_id", length = 36, nullable = true)
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private String legacyOldRoomId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "old_bed_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Bed oldBed;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "registration_id", nullable = true, columnDefinition = "varchar(40)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Registration registration;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "room_transfer_request_id", nullable = true, columnDefinition = "varchar(40)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private RoomTransferRequest roomTransferRequest;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "room_checkout_request_id", nullable = true, columnDefinition = "varchar(40)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private RoomCheckoutRequest roomCheckoutRequest;

    @Column(name = "effective_date", nullable = false)
    private OffsetDateTime effectiveDate;

    @Column(name = "ended_reason", columnDefinition = "TEXT")
    private String endedReason;

    /** Thời hạn đăng ký của lần ở (6 tháng / 1 năm); chuyển phòng, trả phòng kế thừa từ hồ sơ trước. */
    @Enumerated(EnumType.STRING)
    @Column(name = "pricing_period", length = 20)
    private PricingPeriod pricingPeriod;

    /** Ngày kết thúc lưu trú dự kiến = ngày thanh toán đăng ký + thời hạn đăng ký. */
    @Column(name = "expected_end_date")
    private OffsetDateTime expectedEndDate;

    /** Ngày bắt đầu ở của lần ở (đơn theo kỳ lưu trú); chuyển phòng, trả phòng kế thừa. */
    @Column(name = "stay_start_date")
    private LocalDate stayStartDate;

    /** Giá tháng đang áp dụng: giá phòng lúc đăng ký, cập nhật thành giá phòng mới khi chuyển phòng. */
    @Column(name = "monthly_price", precision = 15, scale = 0)
    private BigDecimal monthlyPrice;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    /** Trước khi lưu lần đầu: sinh id, ghi thời điểm tạo. */
    @PrePersist
    void onCreate() {
        syncLegacyLocation();
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
        if (effectiveDate == null) {
            effectiveDate = OffsetDateTime.now(ZoneOffset.UTC);
        }
        createdAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    /** Id sinh viên (đọc từ quan hệ, không nạp entity). */
    public String studentId() {
        return student == null ? null : student.getId();
    }

    /** Id đơn đăng ký (đọc từ quan hệ, không nạp entity). */
    public String registrationId() {
        return registration == null ? null : registration.getId();
    }

    /** Id yêu cầu chuyển phòng (đọc từ quan hệ, không nạp entity). */
    public String roomTransferRequestId() {
        return roomTransferRequest == null ? null : roomTransferRequest.getId();
    }

    /** Id yêu cầu trả phòng (đọc từ quan hệ, không nạp entity). */
    public String roomCheckoutRequestId() {
        return roomCheckoutRequest == null ? null : roomCheckoutRequest.getId();
    }

    public void setBuilding(Building building) {
        locationSnapshot = LocationSnapshot.withBuilding(locationSnapshot, building == null ? null : building.getId());
    }

    public void setFloor(Floor floor) {
        locationSnapshot = LocationSnapshot.withFloor(locationSnapshot, floor == null ? null : floor.getId());
    }

    public Room getRoom() {
        return bed == null ? null : bed.getRoom();
    }

    public void setOldBuilding(Building building) {
        oldLocationSnapshot = LocationSnapshot.withBuilding(oldLocationSnapshot, building == null ? null : building.getId());
    }

    public void setOldFloor(Floor floor) {
        oldLocationSnapshot = LocationSnapshot.withFloor(oldLocationSnapshot, floor == null ? null : floor.getId());
    }

    public Room getOldRoom() {
        return oldBed == null ? null : oldBed.getRoom();
    }

    @PreUpdate
    void onUpdate() {
        syncLegacyLocation();
    }

    private void syncLegacyLocation() {
        legacyRoomId = getRoom() == null ? null : getRoom().getId();
        legacyOldRoomId = getOldRoom() == null ? null : getOldRoom().getId();
    }
}
