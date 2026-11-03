package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.ViolationReason;
import fit.se.smartdormitorymanagementsystemserver.enums.ViolationStatus;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * Lỗi vi phạm nội quy tài chính (chậm đóng điện nước) của MỘT sinh viên. Hóa đơn tính theo phòng,
 * nhưng mỗi người bị ghi lỗi có một dòng riêng, nhờ đó đếm được tái phạm theo từng sinh viên. Lỗi
 * được giữ lại kể cả khi phòng đã đóng tiền; chỉ BQL thu hồi được.
 */
@Data
@Entity
@Table(
    name = "room_utility_violation",
    uniqueConstraints = @UniqueConstraint(columnNames = {"billId", "studentId"}),
    indexes =
/** Lỗi vi phạm đóng tiền điện nước. */
        @Index(name = "idx_room_utility_violation_repeat", columnList = "student_id,created_at"))
public class RoomUtilityViolation {
  @Id
  @Column(length = 36)
  private String id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "bill_id", nullable = false, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private RoomUtilityBill bill;

  /** Compatibility column only; business reads follow bill.room. */
  @Column(name = "room_id", nullable = false, length = 36)
  @Getter(AccessLevel.NONE)
  @Setter(AccessLevel.NONE)
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private String legacyRoomId;

  @Column(nullable = false, length = 30)
  private String roomCode;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "student_id", nullable = false, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Student student;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private ViolationReason reason;

  /** Tổng tiền hóa đơn phòng lúc ghi lỗi. */
  @Column(precision = 19, scale = 0, nullable = false)
  private BigDecimal amount;

  /** Số ngày quá hạn lúc ghi lỗi. */
  private int overdueDays;

  private Instant createdAt;

  /** Báo cáo dẫn tới lỗi này (null nếu ghi lỗi cả phòng). */
  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "report_id", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private RoomUtilityReport report;

  /** Null ở dữ liệu cũ = ACTIVE. */
  @Enumerated(EnumType.STRING)
  @Column(length = 20)
  private ViolationStatus status;

  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "revoked_by", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private User revokedBy;

  private Instant revokedAt;

  @Column(columnDefinition = "TEXT")
  private String revokeReason;

  /** Trạng thái, kể cả dữ liệu cũ. */
  public ViolationStatus currentStatus() {
    return status == null ? ViolationStatus.ACTIVE : status;
  }

    /** Id hóa đơn (đọc từ quan hệ, không nạp entity). */
    public String billId() {
        return bill == null ? null : bill.getId();
    }

    /** Id phòng qua hóa đơn; các truy vấn danh sách fetch bill để tránh N+1. */
    public String roomId() {
        Room room = getRoom();
        return room == null ? null : room.getId();
    }

    /** Id sinh viên (đọc từ quan hệ, không nạp entity). */
    public String studentId() {
        return student == null ? null : student.getId();
    }

    /** Id phản ánh (đọc từ quan hệ, không nạp entity). */
    public String reportId() {
        return report == null ? null : report.getId();
    }

    /** Id người thu hồi (đọc từ quan hệ, không nạp entity). */
    public String revokedById() {
        return revokedBy == null ? null : revokedBy.getId();
    }
    /** Room is owned by the bill; this getter is not a persistent association. */
    public Room getRoom() {
        return bill == null ? null : bill.getRoom();
    }

    public void setBill(RoomUtilityBill bill) {
        this.bill = bill;
        syncLegacyRoomId();
    }

    @PrePersist
    @PreUpdate
    void syncLegacyRoomId() {
        legacyRoomId = bill == null ? null : bill.roomId();
    }
}
