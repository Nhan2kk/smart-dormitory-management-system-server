package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomUtilityBillStage;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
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

  /** Chưa đóng, đã hết thời gian được đóng trễ. */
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

  // ── Mốc thời gian: tính một lần lúc phát hành (BillMilestoneCalculator) ────────────────

  /** Phiên bản cấu hình đã dùng để tính các mốc. */
  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "schedule_id", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private RoomUtilitySchedule schedule;

  /** Gửi nhắc sắp tới hạn thanh toán. */
  private Instant dueSoonAt;

  /** Hạn thanh toán. */
  @Column(nullable = false)
  private Instant dueAt;

  /** Hết thời gian được đóng trễ: chưa đóng sau mốc này thì hóa đơn quá hạn. */
  private Instant graceEndsAt;

  /** Trạng thái hiển thị, luôn được cập nhật bằng {@link #refreshStage()}. */
  @Enumerated(EnumType.STRING)
  @Column(length = 40)
  private RoomUtilityBillStage stage;

  /** Đã gửi nhắc sắp tới hạn. */
  private Instant dueSoonNotifiedAt;

  /** Đã chuyển sang quá hạn và báo phòng, BQL. */
  private Instant overdueNotifiedAt;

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

  /** Hết thời gian được đóng trễ; hóa đơn cũ chưa có mốc này thì dùng hạn thanh toán. */
  public Instant lateUntil() {
    return graceEndsAt == null ? dueAt : graceEndsAt;
  }

  /** Suy ra trạng thái hiển thị rồi lưu vào {@link #stage}. Gọi sau mỗi thay đổi trạng thái. */
  public RoomUtilityBillStage refreshStage() {
    stage = computeStage();
    return stage;
  }

  /** Trạng thái hiển thị suy ra từ status và thời điểm thanh toán, không ghi vào entity. */
  public RoomUtilityBillStage computeStage() {
    if (isUnpaid())
      return STATUS_OVERDUE.equals(status) ? RoomUtilityBillStage.OVERDUE : RoomUtilityBillStage.UNPAID;
    return paidAt != null && paidAt.isAfter(lateUntil())
        ? RoomUtilityBillStage.PAID_LATE
        : RoomUtilityBillStage.PAID;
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
