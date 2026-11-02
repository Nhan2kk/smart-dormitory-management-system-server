package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * Một phiên bản cấu hình lịch chốt, hạn đóng và các mốc xử lý khi chậm đóng điện nước. Mỗi lần BQL
 * lưu là một phiên bản mới có ngày hiệu lực ở tương lai; hóa đơn dùng phiên bản có hiệu lực lúc chốt.
 *
 * <p>Các trường kiểu đối tượng (Integer/Boolean) có thể null ở phiên bản cũ: khi đó dùng giá trị mặc
 * định trong RoomUtilityPolicy.
 */
@Data
@Entity
@Table(name = "room_utility_schedule")
public class RoomUtilitySchedule {
  @Id private String id;

  /** Ngày chốt chỉ số mỗi tháng (1–31). Tháng ngắn hơn thì chốt vào ngày cuối tháng. */
  private int closeDay;

  /** Giờ chốt chỉ số (0–23). */
  private int closeHour;

  /** Hạn đóng = ngày chốt + số ngày này, lúc {@link #dueHour}:{@link #dueMinute}. */
  private int paymentDays;

  /** Giờ của hạn đóng (0–23). */
  private int dueHour;

  /** Phút của hạn đóng (0–59). Null ở phiên bản cũ = 0. */
  private Integer dueMinute;

  /** Chỉ có ở phiên bản lưu theo kiểu "hạn là ngày X trong tháng"; phiên bản mới để null. */
  private Integer dueDayOfMonth;

  /** Chỉ có ở phiên bản cũ ("thời gian đóng tối thiểu"); null = phát hành trễ tính paymentDays từ ngày phát hành. */
  private Integer minPaymentDays;

  /** Số giờ trước hạn bắt đầu nhắc "sắp hết hạn". */
  private Integer dueSoonWarningHours;

  /** Giờ trong ngày (0–23) gửi nhắc nợ hằng ngày sau khi quá hạn. */
  private Integer dailyReminderHour;

  /** Số ngày ân hạn sau hạn đóng. Hết ân hạn thì ghi lỗi vi phạm. */
  private Integer gracePeriodDays;

  /** Gửi cảnh báo cuối trước khi hết ân hạn bao nhiêu giờ. */
  private Integer finalWarningHoursBeforeGraceEnd;

  /** Có đề nghị tạm ngưng điện nước khi hết ân hạn mà phòng vẫn chưa đóng hay không. */
  private Boolean suspensionEnabled;

  /** Quá hạn bao nhiêu ngày thì đề nghị kỷ luật cả phòng. */
  private Integer disciplineOverdueDays;

  /** Sinh viên có bao nhiêu lỗi còn hiệu lực thì đề nghị kỷ luật sinh viên đó. */
  private Integer disciplineViolationCount;

  /** Khoảng thời gian (tháng) dùng để đếm lỗi tái phạm. */
  private Integer disciplineWindowMonths;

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
