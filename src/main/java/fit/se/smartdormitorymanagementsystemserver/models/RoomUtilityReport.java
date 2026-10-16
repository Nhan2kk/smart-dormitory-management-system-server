package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.UtilityReportStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.UtilityReportType;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;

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
    uniqueConstraints = @UniqueConstraint(columnNames = {"billId", "reporterId"}))
public class RoomUtilityReport {
  @Id
  @Column(length = 36)
  private String id;

  @Column(nullable = false, length = 36)
  private String billId;

  @Column(nullable = false, length = 36)
  private String roomId;

  /** Người gửi báo cáo. Không hiển thị cho người bị báo. */
  @Column(nullable = false, length = 36)
  private String reporterId;

  /** Trưởng phòng tại thời điểm báo cáo. */
  @Column(nullable = false, length = 36)
  private String representativeId;

  /** Người bị báo. Null ở dữ liệu cũ: khi đó người bị báo là trưởng phòng. */
  @Column(length = 36)
  private String accusedStudentId;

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
  @Column(length = 36)
  private String reviewedBy;

  private Instant reviewedAt;

  /** Lý do chấp nhận hoặc bác bỏ. */
  @Column(columnDefinition = "TEXT")
  private String reviewNote;

  /** Người gửi đã rút báo cáo. */
  private Instant withdrawnAt;

  /** Người bị báo, kể cả dữ liệu cũ chưa có cột accusedStudentId. */
  public String accused() {
    return accusedStudentId == null ? representativeId : accusedStudentId;
  }

  /** Loại báo cáo, kể cả dữ liệu cũ. */
  public UtilityReportType currentType() {
    return type == null ? UtilityReportType.REPRESENTATIVE_COLLECTED : type;
  }

  /** Trạng thái xét, kể cả dữ liệu cũ. */
  public UtilityReportStatus currentStatus() {
    return status == null ? UtilityReportStatus.PENDING : status;
  }
}
