package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomTransferStatus;
import jakarta.persistence.*;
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

@Data
@Entity
@Table(name = "room_transfer_requests")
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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_building_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Building currentBuilding;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_floor_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Floor currentFloor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_room_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Room currentRoom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_bed_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Bed currentBed;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "desired_building_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Building desiredBuilding;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "desired_floor_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Floor desiredFloor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "desired_room_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Room desiredRoom;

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

    @Column(name = "processed_by", length = 100)
    private String processedBy;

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

    @Column(name = "old_monthly_price", precision = 14, scale = 2)
    private BigDecimal oldMonthlyPrice;
    @Column(name = "new_monthly_price", precision = 14, scale = 2)
    private BigDecimal newMonthlyPrice;
    @Column(name="price_remaining_months",precision=12,scale=6)
    private BigDecimal priceRemainingMonths;
    @Column(name="price_total_months",precision=12,scale=6)
    private BigDecimal priceTotalMonths;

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

    @PrePersist
    void onCreate() {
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

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public String studentId() {
        return student == null ? null : student.getId();
    }

    public String originCheckInId() {
        return originCheckIn == null ? null : originCheckIn.getId();
    }
}
