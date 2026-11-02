package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.RefundSource;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * Nhật ký một lần KTX hoàn tiền cho sinh viên. Ghi một lần lúc BQL xác nhận đã hoàn (kèm minh chứng)
 * và không sửa sau đó. Thông tin sinh viên, tài khoản nhận và người hoàn được chụp tại thời điểm hoàn
 * để tra cứu đúng như lúc chuyển khoản, kể cả khi hồ sơ thay đổi sau này.
 */
@Data
@Entity
@Table(
    name = "refund_log",
    uniqueConstraints = {
      @UniqueConstraint(name = "uk_refund_log_code", columnNames = "refund_code"),
      @UniqueConstraint(name = "uk_refund_log_request", columnNames = {"source", "request_id"})
    },
    indexes = {
      @Index(name = "idx_refund_log_refunded_at", columnList = "refunded_at"),
      @Index(name = "idx_refund_log_student", columnList = "student_id")
    })
/** Nhật ký hoàn tiền. */
public class RefundLog {
  @Id
  @Column(length = 36)
  private String id;

  /** Mã hoàn tiền dễ đọc, ví dụ HT-20261017-4F9A2C. */
  @Column(name = "refund_code", nullable = false, length = 30)
  private String refundCode;

  // ── Nguồn hoàn tiền ──────────────────────────────────────────────────────────────

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private RefundSource source;

  /** ID yêu cầu trả phòng / chuyển phòng. */
  @Column(name = "request_id", nullable = false, length = 36)
  private String requestId;

  /** Phòng trả (trả phòng) hoặc phòng đang ở (chuyển phòng). */
  @Column(length = 30)
  private String roomCode;

  /** Phòng chuyển đến (chỉ chuyển phòng). */
  @Column(length = 30)
  private String targetRoomCode;

  // ── Sinh viên nhận tiền (chụp lúc hoàn) ────────────────────────────────────────

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "student_id", nullable = false, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Student student;

  @Column(length = 30)
  private String studentCode;

  @Column(length = 150)
  private String studentName;

  @Column(length = 150)
  private String accountHolder;

  @Column(length = 100)
  private String accountNumber;

  @Column(length = 150)
  private String bankName;

  @Column(length = 255)
  private String bankBranch;

  // ── Hoàn cho khoản nào ──────────────────────────────────────────────────────────

  /** Tiền cọc được hoàn (trả phòng). */
  @Column(precision = 14, scale = 2)
  private BigDecimal depositAmount;

  /** Tiền thuê đã đóng nhưng chưa ở hết (trả phòng). */
  @Column(precision = 14, scale = 2)
  private BigDecimal rentAmount;

  /** Tiền chênh lệch khi chuyển sang phòng rẻ hơn (chuyển phòng). */
  @Column(precision = 14, scale = 2)
  private BigDecimal priceDifferenceAmount;

  /** Phần đã cấn trừ vào các hóa đơn sinh viên còn nợ (không chi ra). */
  @Column(precision = 14, scale = 2)
  private BigDecimal debtOffsetAmount;

  /** Số tiền KTX thực chuyển cho sinh viên. */
  @Column(precision = 14, scale = 2, nullable = false)
  private BigDecimal amount;

  // ── Người hoàn, thời điểm, minh chứng ───────────────────────────────────────────

  @Column(name = "refunded_at", nullable = false)
  private OffsetDateTime refundedAt;

  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "refunded_by_id", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private User refundedBy;

  @Column(length = 100)
  private String refundedByUsername;

  @Column(length = 150)
  private String refundedByName;

  /** ID các tệp minh chứng (ảnh chuyển khoản, biên lai), ngăn cách bằng dấu phẩy. */
  @Column(columnDefinition = "TEXT")
  private String proofAttachmentIds;

  @Column(columnDefinition = "TEXT")
  private String note;

  private OffsetDateTime createdAt;

    /** Id sinh viên (đọc từ quan hệ, không nạp entity). */
    public String studentId() {
        return student == null ? null : student.getId();
    }

    /** Id người hoàn tiền (đọc từ quan hệ, không nạp entity). */
    public String refundedById() {
        return refundedBy == null ? null : refundedBy.getId();
    }
}
