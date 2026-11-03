package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutRequestType;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus;
import jakarta.persistence.*;
import fit.se.smartdormitorymanagementsystemserver.models.embeddable.LocationSnapshot;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Yêu cầu trả phòng (bảng room_checkout_requests). */
@Data
@Entity
@Table(name = "room_checkout_requests", indexes = @Index(name = "idx_checkout_processor", columnList = "processed_by_user_id"))
public class RoomCheckoutRequest {
    @Id
    @Column(length = 40, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Student student;

    @Column(name = "student_code", length = 30)
    private String studentCode;

    @Column(name = "student_name", length = 150)
    private String studentName;

    @Column(length = 150)
    private String faculty;

    @Column(name = "class_name", length = 50)
    private String className;

    @Column(length = 20)
    private String phone;

    @Column(length = 150)
    private String email;

    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "buildingId", column = @Column(name = "building_id", length = 36, nullable = false)),
        @AttributeOverride(name = "floorId", column = @Column(name = "floor_id", length = 36, nullable = true))
    })
    private LocationSnapshot locationSnapshot;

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

    @Column(name = "submitted_at", nullable = false)
    private OffsetDateTime submittedAt;

    @Column(name = "expected_checkout_date", nullable = false)
    private LocalDate expectedCheckoutDate;

    /** Ngày sinh viên đề xuất BQL lên kiểm tra phòng (null với yêu cầu tạo trước khi có bước kiểm tra). */
    @Column(name = "preferred_inspection_date")
    private LocalDate preferredInspectionDate;

    /** Ngày BQL chốt kiểm tra phòng. */
    @Column(name = "inspection_date")
    private LocalDate inspectionDate;

    @Column(name = "inspection_scheduled_by", length = 100)
    private String inspectionScheduledBy;

    @Column(name = "inspection_scheduled_at")
    private OffsetDateTime inspectionScheduledAt;

    @Column(name = "inspection_completed_by", length = 100)
    private String inspectionCompletedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RoomCheckoutStatus status = RoomCheckoutStatus.PENDING;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "student_note", length = 500)
    private String studentNote;

    @ElementCollection
    @CollectionTable(
            name = "room_checkout_request_attachments",
            joinColumns = @JoinColumn(name = "request_id"))
    @Column(name = "attachment_id", length = 36)
    private List<String> attachmentIds = new ArrayList<>();

    @Column(name = "processed_note", columnDefinition = "TEXT")
    private String processedNote;

    /** Username at processing time, preserved for existing API responses and legacy records. */
    @Column(name = "processed_by", length = 100)
    @lombok.Setter(lombok.AccessLevel.NONE)
    private String processedBy;

    /** Most recent primary processor; null for pending, automated or unlinked legacy records. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "processed_by_user_id", foreignKey = @ForeignKey(name = "fk_checkout_processor_user"))
    @lombok.Setter(lombok.AccessLevel.NONE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User processedByUser;

    @Column(name = "processed_at")
    private OffsetDateTime processedAt;

    @Column(name = "deposit_amount", precision = 14, scale = 2)
    private BigDecimal depositAmount;

    @Column(name = "total_incurred_cost", precision = 14, scale = 2)
    private BigDecimal totalIncurredCost;

    @Column(name = "total_paid_cost", precision = 14, scale = 2)
    private BigDecimal totalPaidCost;

    @Column(name = "outstanding_debt", precision = 14, scale = 2)
    private BigDecimal outstandingDebt;

    @Column(name = "deposit_refund_amount", precision = 14, scale = 2)
    private BigDecimal depositRefundAmount;

    @Column(name = "remaining_debt_after_deposit", precision = 14, scale = 2)
    private BigDecimal remainingDebtAfterDeposit;

    @Column(name = "settled_at")
    private OffsetDateTime settledAt;

    /** Tiền thuê đã đóng cả kỳ nhưng chưa ở hết — KTX hoàn lại cho sinh viên, tính GỘP trước khi cấn trừ nợ
     * (null nếu không có). */
    @Column(name = "rent_refund_amount", precision = 14, scale = 2)
    private BigDecimal rentRefundAmount;

    /** Phần tiền hoàn đã cấn trừ vào hoá đơn sinh viên còn nợ (chỉ cấn trừ khi trả phòng). null nếu không có. */
    @Column(name = "debt_offset_amount", precision = 14, scale = 2)
    private BigDecimal debtOffsetAmount;

    /** Phần tiền hoàn còn lại KTX thực chi cho sinh viên sau cấn trừ (có chứng từ). null nếu không có. */
    @Column(name = "refund_payout_amount", precision = 14, scale = 2)
    private BigDecimal refundPayoutAmount;

    /** Thành phần công thức tính rentRefundAmount (giá thuê 1 tháng x số tháng còn lại), để FE giải thích. */
    @Column(name = "monthly_rent_price", precision = 14, scale = 2)
    private BigDecimal monthlyRentPrice;

    @Column(name = "used_months", precision = 4, scale = 1)
    private BigDecimal usedMonths;

    @Column(name = "remaining_months", precision = 4, scale = 1)
    private BigDecimal remainingMonths;

    @Column(name = "total_months", precision = 4, scale = 1)
    private BigDecimal totalMonths;

    /** NORMAL: sinh viên tự gửi; TERM_END: hệ thống tạo trước khi hết kỳ 14 ngày, không tự hết hạn. */
    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false, length = 20, columnDefinition = "varchar(20) default 'NORMAL'")
    private RoomCheckoutRequestType requestType = RoomCheckoutRequestType.NORMAL;

    /** Tổng đền bù tài sản hư hao mà sinh viên phải chịu (đã sinh hoá đơn). */
    @Column(name = "compensation_amount", precision = 14, scale = 2)
    private BigDecimal compensationAmount;

    @Column(name = "asset_inspection_completed_at")
    private OffsetDateTime assetInspectionCompletedAt;

    /** Còn hoá đơn sinh viên phải thanh toán trước khi hoàn tất. */
    @Column(name = "settlement_required", nullable = false)
    private boolean settlementRequired;

    @Column(name = "refund_confirmed", nullable = false)
    private boolean refundConfirmed;

    @Column(name = "refund_confirmed_by", length = 100)
    private String refundConfirmedBy;

    @Column(name = "refund_confirmed_at")
    private OffsetDateTime refundConfirmedAt;

    /** Chứng từ BQL đã hoàn trả tiền thuê cho sinh viên. Bất biến sau khi lưu. */
    @ElementCollection
    @CollectionTable(
            name = "room_checkout_request_refund_proofs",
            joinColumns = @JoinColumn(name = "request_id"))
    @Column(name = "attachment_id", length = 36)
    private List<String> refundProofAttachmentIds = new ArrayList<>();

    @Column(name = "forced_completion_note", columnDefinition = "TEXT")
    private String forcedCompletionNote;

    @Column(name = "forced_completion_by", length = 100)
    private String forcedCompletionBy;

    @Column(name = "forced_completion_at")
    private OffsetDateTime forcedCompletionAt;

    /** Thời điểm sinh viên thật sự rời phòng (giường được giải phóng). null nếu chưa — giường được giữ
     * đến hết ngày trả phòng dự kiến. */
    @Column(name = "vacated_at")
    private OffsetDateTime vacatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** Trước khi lưu lần đầu: ghi thời điểm tạo, ghi thời điểm cập nhật, ghi thời điểm gửi. */
    @PrePersist
    void onCreate() {
        syncLegacyLocation();
        if (id == null || id.isBlank()) {
            id = "YCTP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (submittedAt == null) {
            submittedAt = now;
        }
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
}
