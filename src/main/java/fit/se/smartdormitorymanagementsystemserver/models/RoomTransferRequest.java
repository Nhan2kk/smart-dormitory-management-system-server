package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomTransferStatus;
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

/** Yêu cầu chuyển phòng (bảng room_transfer_requests). */
@Data
@Entity
@Table(name = "room_transfer_requests", indexes = @Index(name = "idx_transfer_processor", columnList = "processed_by_user_id"))
public class RoomTransferRequest {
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

    @Column(name = "submitted_at", nullable = false)
    private OffsetDateTime submittedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RoomTransferStatus status = RoomTransferStatus.PENDING;

    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "buildingId", column = @Column(name = "current_building_id", length = 36, nullable = true)),
        @AttributeOverride(name = "floorId", column = @Column(name = "current_floor_id", length = 36, nullable = true))
    })
    private LocationSnapshot currentLocationSnapshot;

    @Column(name = "current_room_id", length = 36, nullable = true)
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private String legacyCurrentRoomId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_bed_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Bed currentBed;

    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "buildingId", column = @Column(name = "desired_building_id", length = 36, nullable = false)),
        @AttributeOverride(name = "floorId", column = @Column(name = "desired_floor_id", length = 36, nullable = true))
    })
    private LocationSnapshot desiredLocationSnapshot;

    @Column(name = "desired_room_id", length = 36, nullable = false)
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private String legacyDesiredRoomId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "desired_bed_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Bed desiredBed;

    @Column(nullable = false, length = 500)
    private String reason;

    @ElementCollection
    @CollectionTable(
            name = "room_transfer_request_attachments",
            joinColumns = @JoinColumn(name = "request_id"))
    @Column(name = "attachment_id", length = 36)
    private List<String> attachmentIds = new ArrayList<>();

    /** Chứng từ BQL đã hoàn trả tiền chênh lệch cho sinh viên (ảnh chuyển khoản / biên lai). Bất biến sau khi lưu. */
    @ElementCollection
    @CollectionTable(
            name = "room_transfer_request_refund_proofs",
            joinColumns = @JoinColumn(name = "request_id"))
    @Column(name = "attachment_id", length = 36)
    private List<String> refundProofAttachmentIds = new ArrayList<>();

    @Column(name = "processed_note", columnDefinition = "TEXT")
    private String processedNote;

    /** Username at processing time, preserved for existing API responses and legacy records. */
    @Column(name = "processed_by", length = 100)
    @lombok.Setter(lombok.AccessLevel.NONE)
    private String processedBy;

    /** Most recent primary processor; null for pending, automated or unlinked legacy records. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "processed_by_user_id", foreignKey = @ForeignKey(name = "fk_transfer_processor_user"))
    @lombok.Setter(lombok.AccessLevel.NONE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User processedByUser;

    @Column(name = "processed_at")
    private OffsetDateTime processedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "origin_check_in_id", nullable = true, columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private CheckInRecord originCheckIn;

    /** Ngày sinh viên đề xuất BQL kiểm tra tài sản phòng cũ (null với yêu cầu tạo trước khi có bước kiểm tra). */
    @Column(name = "preferred_inspection_date")
    private LocalDate preferredInspectionDate;

    /** Ngày BQL chốt kiểm tra tài sản phòng cũ. */
    @Column(name = "inspection_date")
    private LocalDate inspectionDate;

    @Column(name = "inspection_scheduled_by", length = 100)
    private String inspectionScheduledBy;

    @Column(name = "inspection_scheduled_at")
    private OffsetDateTime inspectionScheduledAt;

    @Column(name = "inspection_completed_by", length = 100)
    private String inspectionCompletedBy;

    @Column(name = "asset_inspection_completed_at")
    private OffsetDateTime assetInspectionCompletedAt;

    @OneToMany(mappedBy = "roomTransferRequest", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<RoomTransferAssetEvaluation> assetEvaluations = new ArrayList<>();

    /** Chênh lệch tiền phòng (đã prorate theo số ngày còn lại của kỳ ở hiện tại) phải thu thêm —
     * null/0 nếu phòng mới không đắt hơn phòng cũ (không tạo bill, không giảm trừ/hoàn tiền). */
    @Column(name = "price_difference_amount", precision = 14, scale = 2)
    private BigDecimal priceDifferenceAmount;

    /** Sinh viên đã tick xác nhận sẽ thanh toán/nhận khoản chênh lệch tiền phòng lúc tạo yêu cầu — bắt buộc khi
     * chênh lệch khác 0, BQL chỉ được duyệt khi đã xác nhận. */
    @Column(
            name = "price_difference_acknowledged",
            nullable = false,
            columnDefinition = "BOOLEAN NOT NULL DEFAULT FALSE")
    private boolean priceDifferenceAcknowledged;

    @Column(name = "price_difference_acknowledged_at")
    private OffsetDateTime priceDifferenceAcknowledgedAt;

    /** Số tiền chênh lệch (có dấu: dương = sinh viên nộp thêm, âm = KTX hoàn lại) hiển thị cho sinh viên lúc xác nhận. */
    @Column(name = "acknowledged_price_difference", precision = 14, scale = 2)
    private BigDecimal acknowledgedPriceDifference;

    /** Tổng tiền đền bù tài sản hư hao mà sinh viên phải chịu (costResponsibility = STUDENT). */
    @Column(name = "compensation_amount", precision = 14, scale = 2)
    private BigDecimal compensationAmount;

    /** Số tiền KTX phải hoàn trả lại cho sinh viên (giá trị dương) — có khi phòng mới rẻ hơn phòng
     * cũ (chênh lệch giá âm). null nếu phòng mới không rẻ hơn. */
    @Column(name = "refund_amount", precision = 14, scale = 2)
    private BigDecimal refundAmount;

    /** BQL tick xác nhận đã hoàn trả xong số tiền refundAmount — có thể tick ngay lúc duyệt (nếu
     * đã chuẩn bị sẵn tiền) hoặc xác nhận sau qua endpoint mark-refunded. Không có hạn xử lý (khác
     * với settlementDueAt của bill) vì đây là tiền KTX nợ sinh viên, không phải ngược lại. */
    @Column(name = "refund_confirmed", nullable = false)
    private boolean refundConfirmed;

    @Column(name = "refund_confirmed_by", length = 100)
    private String refundConfirmedBy;

    @Column(name = "refund_confirmed_at")
    private OffsetDateTime refundConfirmedAt;

    /** true nếu có hoá đơn tất toán (chênh lệch giá và/hoặc đền bù) cần thanh toán trước khi hoàn
     * tất thủ tục chuyển phòng (đổi giường thật). */
    @Column(name = "settlement_required", nullable = false)
    private boolean settlementRequired;

    @Column(name = "settlement_due_at")
    private OffsetDateTime settlementDueAt;

    /** Thời điểm tất toán xong (mọi hoá đơn PAID) và đổi giường thật. */
    @Column(name = "settled_at")
    private OffsetDateTime settledAt;

    /** Thời điểm hệ thống tự đánh dấu hết hạn tất toán (quá settlementDueAt mà chưa thanh toán). */
    @Column(name = "expired_at")
    private OffsetDateTime expiredAt;

    /** BQL xác nhận hoàn tất chuyển phòng ngoài quy trình (SV đã dọn sang phòng mới trong thực tế)
     * dù hoá đơn tất toán chưa thanh toán — nợ vẫn giữ nguyên trên hệ thống, sẽ tự trừ vào lần trả
     * phòng cuối kỳ (RoomCheckoutRequestService.settle() cộng dồn mọi bill PENDING của sinh viên). */
    @Column(name = "forced_completion_note", columnDefinition = "TEXT")
    private String forcedCompletionNote;

    @Column(name = "forced_completion_by", length = 100)
    private String forcedCompletionBy;

    @Column(name = "forced_completion_at")
    private OffsetDateTime forcedCompletionAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** Trước khi lưu lần đầu: ghi thời điểm tạo, ghi thời điểm cập nhật, ghi thời điểm gửi. */
    @PrePersist
    void onCreate() {
        syncLegacyLocation();
        if (id == null || id.isBlank()) {
            String prefix = originCheckIn != null ? "YCCP-CI-" : "YCCP-";
            id = prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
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

    /** Id biên bản nhận phòng gốc (đọc từ quan hệ, không nạp entity). */
    public String originCheckInId() {
        return originCheckIn == null ? null : originCheckIn.getId();
    }

    public void setCurrentBuilding(Building building) {
        currentLocationSnapshot = LocationSnapshot.withBuilding(currentLocationSnapshot, building == null ? null : building.getId());
    }

    public void setCurrentFloor(Floor floor) {
        currentLocationSnapshot = LocationSnapshot.withFloor(currentLocationSnapshot, floor == null ? null : floor.getId());
    }

    public Room getCurrentRoom() {
        return currentBed == null ? null : currentBed.getRoom();
    }

    public void setDesiredBuilding(Building building) {
        desiredLocationSnapshot = LocationSnapshot.withBuilding(desiredLocationSnapshot, building == null ? null : building.getId());
    }

    public void setDesiredFloor(Floor floor) {
        desiredLocationSnapshot = LocationSnapshot.withFloor(desiredLocationSnapshot, floor == null ? null : floor.getId());
    }

    public Room getDesiredRoom() {
        return desiredBed == null ? null : desiredBed.getRoom();
    }

    private void syncLegacyLocation() {
        legacyCurrentRoomId = getCurrentRoom() == null ? null : getCurrentRoom().getId();
        legacyDesiredRoomId = getDesiredRoom() == null ? null : getDesiredRoom().getId();
    }

    /** Records the stable account identity and the existing username snapshot together. */
    public void recordProcessing(User actor) {
        RequestProcessingActor.requireStaff(actor);
        processedByUser = actor;
        processedBy = actor.getUsername();
    }
}
