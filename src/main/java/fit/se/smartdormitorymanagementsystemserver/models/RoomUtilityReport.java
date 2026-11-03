package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.UtilityReportStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.UtilityReportType;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * Báo cáo tách trách nhiệm: một thành viên báo một người trong phòng (trưởng phòng đã thu tiền mà
 * không đóng, hoặc thành viên không góp tiền). BQL xét; báo cáo được chấp nhận thì chỉ người bị báo bị
 * ghi lỗi thay vì cả phòng. Mỗi người gửi tối đa một báo cáo cho mỗi hóa đơn (rút rồi gửi lại thì dùng
 * lại dòng cũ).
 */
@Data
@Entity
@Table(
    name = "room_utility_report",
    uniqueConstraints = @UniqueConstraint(columnNames = {"bill_id", "reporter_id"}))
/** Phản ánh điện nước giữa thành viên. */
public class RoomUtilityReport {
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

  /** Người gửi báo cáo. Không hiển thị cho người bị báo. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "reporter_id", nullable = false, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Student reporter;

  /** Trưởng phòng tại thời điểm báo cáo; null khi phòng chưa có trưởng phòng. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "representative_id", columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Student representative;

  /** Người bị báo. Null ở dữ liệu cũ: khi đó người bị báo là trưởng phòng. */
  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "accused_student_id", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Student accusedStudent;

  /** Loại báo cáo, tự xác định theo người bị báo. Null ở dữ liệu cũ = REPRESENTATIVE_COLLECTED. */
  @Enumerated(EnumType.STRING)
  @Column(length = 30)
  private UtilityReportType type;

  /** Trạng thái xét. Null ở dữ liệu cũ = PENDING. */
  @Enumerated(EnumType.STRING)
  @Column(length = 20)
  private UtilityReportStatus status;

  @Column(columnDefinition = "TEXT", nullable = false)
  private String content;

  private Instant createdAt;

  /** BQL đã xét. */
  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "reviewed_by", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private User reviewedBy;

  private Instant reviewedAt;

  /** Lý do chấp nhận hoặc bác bỏ. */
  @Column(columnDefinition = "TEXT")
  private String reviewNote;

  /** Người gửi đã rút báo cáo. */
  private Instant withdrawnAt;

  /** Người bị báo, kể cả dữ liệu cũ chưa có cột accusedStudentId. */
  public String accused() {
    return accusedStudentId() == null ? representativeId() : accusedStudentId();
  }

  /** Loại báo cáo, kể cả dữ liệu cũ. */
  public UtilityReportType currentType() {
    return type == null ? UtilityReportType.REPRESENTATIVE_COLLECTED : type;
  }

  /** Trạng thái xét, kể cả dữ liệu cũ. */
  public UtilityReportStatus currentStatus() {
    return status == null ? UtilityReportStatus.PENDING : status;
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

    /** Id người phản ánh (đọc từ quan hệ, không nạp entity). */
    public String reporterId() {
        return reporter == null ? null : reporter.getId();
    }

    /** Id sinh viên bị phản ánh (đọc từ quan hệ, không nạp entity). */
    public String accusedStudentId() {
        return accusedStudent == null ? null : accusedStudent.getId();
    }

    /** Id người xét phản ánh (đọc từ quan hệ, không nạp entity). */
    public String reviewedById() {
        return reviewedBy == null ? null : reviewedBy.getId();
    }

    /** Id trưởng phòng; chuỗi rỗng khi không có, giữ đúng giá trị API trả trước đây. */
    public String representativeId() {
        return representative == null ? "" : representative.getId();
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
