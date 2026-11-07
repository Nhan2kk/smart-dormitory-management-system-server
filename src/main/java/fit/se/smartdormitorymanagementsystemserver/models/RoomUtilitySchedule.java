package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * Một phiên bản cấu hình lịch chốt và thanh toán điện nước. Mỗi lần BQL lưu là một phiên bản mới có
 * ngày hiệu lực ở tương lai; hóa đơn dùng phiên bản có hiệu lực lúc chốt.
 *
 * <p>Giờ cố định: chốt lúc 00:00, hạn thanh toán và hạn đóng trễ lúc 23:59 (giờ Việt Nam).
 */
@Data
@Entity
@Table(name = "room_utility_schedule")
public class RoomUtilitySchedule {
  @Id private String id;

  /** Ngày chốt chỉ số mỗi tháng (1–28). */
  private int closeDay;

  /**
   * Ngày thanh toán (1–28). Lớn hơn ngày chốt thì là ngày trong cùng tháng chốt, ngược lại là ngày của
   * tháng sau.
   */
  private int dueDay;

  /** Số ngày được đóng trễ sau ngày thanh toán. Hết số ngày này mà chưa đóng thì hóa đơn quá hạn. */
  private int lateDays;

  /** Nhắc trước ngày thanh toán bao nhiêu ngày. */
  private int reminderDays;

  /** Tự động chốt và phát hành hóa đơn khi tới lịch. */
  private boolean automaticIssue;

  /** Thời điểm phiên bản này bắt đầu có hiệu lực. */
  private Instant effectiveFrom;

  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "created_by", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private User creator;

  private Instant createdAt;

  /** Id người tạo (đọc từ quan hệ, không nạp entity). */
  public String createdById() {
    return creator == null ? null : creator.getId();
  }
}
