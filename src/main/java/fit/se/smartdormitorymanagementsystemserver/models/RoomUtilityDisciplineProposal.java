package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.DisciplineReason;
import fit.se.smartdormitorymanagementsystemserver.enums.DisciplineStatus;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * Đề nghị kỷ luật do hệ thống tạo để BQL xem xét. Hệ thống không tự kỷ luật hay chấm dứt hợp đồng:
 * BQL xử lý ngoài hệ thống rồi đánh dấu "Đã xử lý" kèm ghi chú.
 *
 * <ul>
 *   <li>OVERDUE_TOO_LONG: gắn với phòng, {@link #student} = null.
 *   <li>REPEATED_VIOLATIONS: gắn với một sinh viên, {@link #violationCount} = số lỗi đã đếm.
 * </ul>
 */
@Data
@Entity
@Table(
    name = "room_utility_discipline_proposal",
    uniqueConstraints = @UniqueConstraint(columnNames = {"bill_id", "student_id", "reason"}))
/** Đề xuất kỷ luật điện nước. */
public class RoomUtilityDisciplineProposal {
  @Id
  @Column(length = 36)
  private String id;

  /** Hóa đơn làm phát sinh đề nghị. */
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

  /** Sinh viên bị đề nghị (null nếu đề nghị theo phòng). */
  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "student_id", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Student student;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private DisciplineReason reason;

  /** Số lỗi còn hiệu lực trong khoảng xét (chỉ với REPEATED_VIOLATIONS). */
  private Integer violationCount;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private DisciplineStatus status;

  private Instant createdAt;

  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "handled_by", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private User handledBy;

  private Instant handledAt;

  @Column(columnDefinition = "TEXT")
  private String handledNote;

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

    /** Id người xử lý (đọc từ quan hệ, không nạp entity). */
    public String handledById() {
        return handledBy == null ? null : handledBy.getId();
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
