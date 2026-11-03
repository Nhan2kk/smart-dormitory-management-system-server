package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomServiceState;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomUtilityBillStage;
import fit.se.smartdormitorymanagementsystemserver.enums.ViolationTarget;
import fit.se.smartdormitorymanagementsystemserver.models.converter.ViolationTargetConverter;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * Hóa đơn điện nước tổng của một phòng cho một kỳ. Số tiền, thành viên của kỳ và các mốc thời gian
 * được chụp lúc phát hành và không đổi sau đó.
 */
@Data
@Entity
@Table(
    name = "room_utility_bill",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uq_room_utility_period",
            columnNames = {"room_id", "period_from", "period_to"}),
    indexes = {
      @Index(name = "idx_room_utility_due", columnList = "status,due_at"),
      @Index(name = "idx_room_utility_history", columnList = "room_id,period_to")
    })
/** Hóa đơn điện nước của phòng. */
public class RoomUtilityBill {
  /** Chưa đóng, chưa tới hạn. */
  public static final String STATUS_PENDING = "PENDING";

  /** Chưa đóng, đã quá hạn. */
  public static final String STATUS_OVERDUE = "OVERDUE";

  /** Đã đóng. */
  public static final String STATUS_PAID = "PAID";

  @Id
  @Column(length = 36)
  private String id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "room_id", nullable = false, updatable = false, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Room room;

  @Column(nullable = false)
  private String roomCode;

  @Column(nullable = false)
  private Instant periodFrom;

  @Column(nullable = false)
  private Instant periodTo;

  @Column(nullable = false)
  private Instant issuedAt;

  /** Trưởng phòng lúc phát hành. */
  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "representative_id", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Student representative;

  /** Thành viên của kỳ (chụp lúc phát hành), ngăn cách bằng dấu phẩy. Dùng để ghi lỗi từng người. */
  @Column(columnDefinition = "TEXT", nullable = false)
  private String memberIds;

  @Column(precision = 19, scale = 6)
  private BigDecimal electricityKwh;

  @Column(precision = 19, scale = 6)
  private BigDecimal waterM3;

  @Column(precision = 19, scale = 0, nullable = false)
  private BigDecimal amount;

  @Column(columnDefinition = "TEXT")
  private String pricingSnapshot;

  /** PENDING (chưa đóng) | OVERDUE (quá hạn) | PAID (đã đóng). */
  @Column(nullable = false)
  private String status;

  private boolean finalSettlement;
  private Instant paidAt;
  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "sepay_transaction_id", nullable = true)
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private SepayTransaction sepayTransaction;

  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "paid_by", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Student payer;

  // ── Mốc kế hoạch: tính một lần lúc phát hành (BillMilestoneCalculator) ─────────────────

  /** Phiên bản cấu hình đã dùng để tính các mốc. */
  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "schedule_id", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private RoomUtilitySchedule schedule;

  /** Bắt đầu nhắc sắp hết hạn. */
  private Instant dueSoonAt;

  /** Hạn đóng. */
  @Column(nullable = false)
  private Instant dueAt;

  /** Gửi cảnh báo cuối trước khi hết ân hạn. */
  private Instant finalWarningAt;

  /** Hết ân hạn: ghi lỗi vi phạm, đề nghị tạm ngưng. Cũng là hạn cuối gửi báo cáo. */
  private Instant graceEndsAt;

  /** Đề nghị kỷ luật cả phòng vì quá hạn quá lâu. */
  private Instant disciplineAt;

  /** Giờ gửi nhắc nợ hằng ngày (snapshot cấu hình). */
  private Integer dailyReminderHour;

  /** Có đề nghị tạm ngưng dịch vụ khi hết ân hạn hay không (snapshot cấu hình). */
  private Boolean suspensionEnabled;

  // ── Trạng thái xử lý ───────────────────────────────────────────────────────────────

  /** Giai đoạn hiện tại, luôn được cập nhật bằng {@link #refreshStage()}. */
  @Enumerated(EnumType.STRING)
  @Column(length = 40)
  private RoomUtilityBillStage stage;

  /** Trạng thái dịch vụ điện nước gắn với hóa đơn này. Null = NORMAL. */
  @Enumerated(EnumType.STRING)
  @Column(length = 30)
  private RoomServiceState serviceState;

  /** Ai bị ghi lỗi: cả phòng hay chỉ người bị báo cáo. Null = chưa ghi lỗi. */
  @Convert(converter = ViolationTargetConverter.class)
  @Column(length = 20)
  private ViolationTarget violationTarget;

  // ── Mốc đã xảy ra (null = chưa xảy ra) ────────────────────────────────────────────

  /** Đã gửi nhắc sắp hết hạn. */
  private Instant dueSoonNotifiedAt;

  /** Đã chuyển sang quá hạn và báo phòng, BQL. */
  private Instant overdueNotifiedAt;

  /** Ngày (giờ Việt Nam) đã gửi nhắc nợ hằng ngày gần nhất. Mỗi ngày gửi tối đa một lần. */
  private LocalDate lastDailyReminderOn;

  /** Đã gửi cảnh báo cuối. */
  private Instant finalWarningNotifiedAt;

  /** Hết ân hạn nhưng còn báo cáo chờ xét: thời điểm bắt đầu hoãn ghi lỗi. */
  private Instant violationReviewHeldAt;

  /** Đã ghi lỗi vi phạm. */
  private Instant violationRecordedAt;

  /** Hệ thống đã đề nghị tạm ngưng dịch vụ. */
  private Instant suspensionProposedAt;

  /** BQL xác nhận đã tạm ngưng dịch vụ. */
  private Instant serviceSuspendedAt;

  /** Phòng đã đóng tiền khi đang bị tạm ngưng: yêu cầu BQL khôi phục. */
  private Instant restoreRequestedAt;

  /** BQL xác nhận đã khôi phục dịch vụ. */
  private Instant serviceRestoredAt;

  /** Người BQL thực hiện thao tác dịch vụ gần nhất (tạm ngưng / không tạm ngưng / khôi phục). */
  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "service_action_by", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private User serviceActionBy;

  /** Ghi chú của thao tác dịch vụ gần nhất. */
  @Column(columnDefinition = "TEXT")
  private String serviceNote;

  /** Đã đề nghị kỷ luật cả phòng vì quá hạn quá lâu. */
  private Instant disciplineProposedAt;

  // ── Thanh toán ─────────────────────────────────────────────────────────────────────

  /** SEPAY | CASH | ZERO. */
  @Column(length = 10)
  private String paymentMethod;

  @Column(length = 60)
  private String cashReceiptNo;

  @Column(columnDefinition = "TEXT")
  private String cashProofIds;

  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "cash_collected_by", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private User cashCollectedBy;

  @Column(columnDefinition = "TEXT")
  private String cashNote;

  @Version private long version;

  /** Hóa đơn chưa thanh toán. */
  public boolean isUnpaid() {
    return !STATUS_PAID.equals(status);
  }

  /** Trạng thái dịch vụ, coi null là NORMAL. */
  public RoomServiceState currentServiceState() {
    return serviceState == null ? RoomServiceState.NORMAL : serviceState;
  }

  /**
   * Suy ra giai đoạn từ các mốc đã xảy ra rồi lưu vào {@link #stage}. Gọi sau mỗi thay đổi trạng
   * thái để giai đoạn luôn khớp dữ liệu.
   */
  public RoomUtilityBillStage refreshStage() {
    stage = computeStage();
    return stage;
  }

  /** Giai đoạn suy ra từ các mốc đã xảy ra, không ghi vào entity (dùng khi chỉ đọc). */
  public RoomUtilityBillStage computeStage() {
    RoomUtilityBillStage value;
    if (!isUnpaid()) value = RoomUtilityBillStage.PAID;
    else if (disciplineProposedAt != null) value = RoomUtilityBillStage.DISCIPLINE_PROPOSED;
    else if (violationRecordedAt != null) value = RoomUtilityBillStage.VIOLATION_RECORDED;
    else if (violationReviewHeldAt != null) value = RoomUtilityBillStage.VIOLATION_PENDING_REVIEW;
    else if (finalWarningNotifiedAt != null) value = RoomUtilityBillStage.GRACE_FINAL_WARNING;
    else if (overdueNotifiedAt != null || STATUS_OVERDUE.equals(status))
      value = RoomUtilityBillStage.OVERDUE_IN_GRACE;
    else if (dueSoonNotifiedAt != null) value = RoomUtilityBillStage.DUE_SOON;
    else value = RoomUtilityBillStage.IN_TERM;
    return value;
  }

    /** Id phòng (đọc từ quan hệ, không nạp entity). */
    public String roomId() {
        return room == null ? null : room.getId();
    }

    /** Id lịch chốt điện nước (đọc từ quan hệ, không nạp entity). */
    public String scheduleId() {
        return schedule == null ? null : schedule.getId();
    }

    /** Id trưởng phòng (đọc từ quan hệ, không nạp entity). */
    public String representativeId() {
        return representative == null ? null : representative.getId();
    }

    /** Id người thanh toán (đọc từ quan hệ, không nạp entity). */
    public String paidById() {
        return payer == null ? null : payer.getId();
    }

    /** Id người xử lý tạm ngưng điện nước (đọc từ quan hệ, không nạp entity). */
    public String serviceActionById() {
        return serviceActionBy == null ? null : serviceActionBy.getId();
    }

    /** Id người thu tiền mặt (đọc từ quan hệ, không nạp entity). */
    public String cashCollectedById() {
        return cashCollectedBy == null ? null : cashCollectedBy.getId();
    }

    /** Id giao dịch SePay (đọc từ quan hệ, không nạp entity). */
    public Long sepayTransactionId() {
        return sepayTransaction == null ? null : sepayTransaction.getId();
    }
    /** A bill always belongs to the room it was issued for. */
    public void setRoom(Room room) {
        if (this.room != null && (room == null || !java.util.Objects.equals(this.room.getId(), room.getId()))) {
            throw new IllegalStateException("Cannot change the room of a utility bill");
        }
        this.room = room;
    }
}
