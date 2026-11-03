package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.PricingPeriod;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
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

/** Đơn đăng ký ở KTX (bảng registrations). */
@Data
@Entity
@org.hibernate.annotations.BatchSize(size = 50)
@Table(name = "registrations", indexes = @Index(name = "idx_registration_processor", columnList = "processed_by_user_id"))
public class Registration {
    /** Khóa chính đồng thời là "mã yêu cầu" hiển thị cho người dùng (vd REG-A1B2C3D4E5), theo đề
     * xuất tại STUDENT_FLOWS_FE_INTEGRATION.md mục 2.4 — đơn giản hoá bằng cách không tách riêng
     * UUID nội bộ và mã hiển thị. */
    @Id
    @Column(length = 40, nullable = false, updatable = false)
    private String id;

    /** Id của sinh viên (users.id). Quan hệ tới students.user_id; chưa thêm FK vật lý ở giai đoạn 1. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Student student;

    /** Nullable for registrations created before campaigns are enabled. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "campaign_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private RegistrationCampaign campaign;

    /** Nhóm đối tượng của đợt mà đơn chiếm suất: mã khóa (vd "2026-2027") hoặc "ALL". Snapshot lúc đăng ký để
     * thống kê lượt theo khóa đúng cả khi hồ sơ sinh viên bị sửa về sau. null với đơn cũ. */
    @Column(length = 30)
    private String cohort;

    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "buildingId", column = @Column(name = "building_id", length = 36, nullable = false)),
        @AttributeOverride(name = "floorId", column = @Column(name = "floor_id", length = 36, nullable = false))
    })
    private LocationSnapshot locationSnapshot;

    /** Read-only projection for the AI query allowlist; resolves the historical building, not the current room. */
    @org.hibernate.annotations.Formula("(select location_building.name from buildings location_building where location_building.id = building_id)")
    @lombok.Setter(lombok.AccessLevel.NONE)
    private String historicalBuildingName;

    @Column(name = "room_id", length = 36, nullable = false)
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private String legacyRoomId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bed_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Bed bed;

    /** Thời hạn 6 tháng / 1 năm của đơn cũ; null với đơn của đợt có kỳ lưu trú cố định. */
    @Enumerated(EnumType.STRING)
    @Column(name = "pricing_period", length = 20)
    private PricingPeriod pricingPeriod;

    @Column(name = "total_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount;

    /** Ngày bắt đầu ở = max(ngày bắt đầu kỳ, ngày đăng ký). null với đơn cũ. */
    @Column(name = "stay_start_date")
    private LocalDate stayStartDate;

    /** Ngày hết hạn ở = ngày kết thúc kỳ của đợt. null với đơn cũ. */
    @Column(name = "stay_end_date")
    private LocalDate stayEndDate;

    /** Số tháng của kỳ (N) tại thời điểm đăng ký. */
    @Column(name = "total_months", precision = 4, scale = 1)
    private BigDecimal totalMonths;

    /** Số tháng phải đóng, chốt lúc gửi đăng ký. */
    @Column(name = "billed_months", precision = 4, scale = 1)
    private BigDecimal billedMonths;

    /** Giá tháng của phòng lúc đăng ký (giá tháng đang áp dụng ban đầu). */
    @Column(name = "monthly_price", precision = 15, scale = 0)
    private BigDecimal monthlyPrice;

    /** Đã tới ngày bắt đầu ở nhưng giường còn người cũ: chờ BQL bàn giao giường. */
    @Column(name = "bed_handover_pending", nullable = false, columnDefinition = "boolean default false")
    private boolean bedHandoverPending;

    /** Thời điểm giường được bàn giao (chuyển Đang sử dụng) cho đơn theo kỳ; null = chưa bàn giao. */
    @Column(name = "bed_handed_over_at")
    private OffsetDateTime bedHandedOverAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private RegistrationStatus status = RegistrationStatus.PENDING_PAYMENT;

    @Column(name = "payment_deadline")
    private OffsetDateTime paymentDeadline;

    @Column(name = "paid_at")
    private OffsetDateTime paidAt;

    @Column(name = "processed_note", columnDefinition = "TEXT")
    private String processedNote;

    /** Username at processing time, preserved for existing API responses and legacy records. */
    @Column(name = "processed_by", length = 100)
    @lombok.Setter(lombok.AccessLevel.NONE)
    private String processedBy;

    /** Most recent primary processor; null for pending, automated or unlinked legacy records. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "processed_by_user_id", foreignKey = @ForeignKey(name = "fk_registration_processor_user"))
    @lombok.Setter(lombok.AccessLevel.NONE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User processedByUser;

    @Column(name = "processed_at")
    private OffsetDateTime processedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** Đơn theo kỳ lưu trú cố định (mô hình mới); false với đơn cũ chọn 6 tháng / 1 năm. */
    public boolean hasStayTerm() {
        return pricingPeriod == null && stayEndDate != null && totalMonths != null;
    }

    /** Trước khi lưu lần đầu: ghi thời điểm tạo, ghi thời điểm cập nhật. */
    @PrePersist
    void onCreate() {
        syncLegacyLocation();
        if (id == null || id.isBlank()) {
            id = "REG-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        createdAt = now;
        updatedAt = now;
    }

    /** Trước khi cập nhật: ghi thời điểm cập nhật. */
    @PreUpdate
    void onUpdate() {
        syncLegacyLocation();
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    /** Id sinh viên (đọc từ quan hệ, không nạp entity). */
    public String studentId() {
        return student == null ? null : student.getId();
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

    private void syncLegacyLocation() {
        legacyRoomId = getRoom() == null ? null : getRoom().getId();
    }

    /** Records the stable account identity and the existing username snapshot together. */
    public void recordProcessing(User actor) {
        RequestProcessingActor.requireStaff(actor);
        processedByUser = actor;
        processedBy = actor.getUsername();
    }

    /** Automated approval has a source label, never a fabricated staff account. */
    public void recordAutomatedProcessing(String source) {
        if (!"sepay".equals(source) && !"system".equals(source)) {
            throw new IllegalArgumentException("Nguồn xử lý tự động không hợp lệ");
        }
        processedByUser = null;
        processedBy = source;
    }
}
