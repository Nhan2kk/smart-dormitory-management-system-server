package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilitySchedule;

/**
 * Bộ quy tắc thời gian của một phiên bản cấu hình lịch chốt, đã điền giá trị mặc định cho các trường
 * còn trống (phiên bản cũ). Mọi lớp xử lý chỉ đọc quy tắc qua record này, không đọc thẳng entity.
 *
 * @param closeDay ngày chốt chỉ số mỗi tháng (1–31, tháng ngắn thì lấy ngày cuối tháng)
 * @param closeHour giờ chốt (0–23)
 * @param dueDayOfMonth chỉ có ở các phiên bản lưu theo kiểu "hạn là ngày X trong tháng"; null = hạn tính
 *     theo {@code paymentDays} ngày kể từ ngày chốt (cách cấu hình hiện tại)
 * @param dueHour giờ của hạn đóng
 * @param dueMinute phút của hạn đóng
 * @param paymentDays hạn đóng = ngày chốt + chừng này ngày (lúc {@code dueHour:dueMinute})
 * @param minPaymentDays chỉ có ở phiên bản cũ đã lưu "thời gian đóng tối thiểu"; null = hóa đơn phát hành
 *     trễ được tính {@code paymentDays} ngày kể từ ngày phát hành
 * @param dueSoonWarningHours nhắc "sắp hết hạn" trước hạn bao nhiêu giờ
 * @param dailyReminderHour giờ gửi nhắc nợ hằng ngày sau khi quá hạn
 * @param gracePeriodDays số ngày ân hạn sau hạn đóng
 * @param finalWarningHoursBeforeGraceEnd cảnh báo cuối trước khi hết ân hạn bao nhiêu giờ
 * @param suspensionEnabled có đề nghị tạm ngưng dịch vụ khi hết ân hạn không
 * @param disciplineOverdueDays quá hạn bao nhiêu ngày thì đề nghị kỷ luật cả phòng
 * @param disciplineViolationCount sinh viên có bao nhiêu lỗi thì đề nghị kỷ luật
 * @param disciplineWindowMonths khoảng thời gian (tháng) để đếm lỗi tái phạm
 */
public record RoomUtilityPolicy(
    int closeDay,
    int closeHour,
    Integer dueDayOfMonth,
    int dueHour,
    int dueMinute,
    int paymentDays,
    Integer minPaymentDays,
    int dueSoonWarningHours,
    int dailyReminderHour,
    int gracePeriodDays,
    int finalWarningHoursBeforeGraceEnd,
    boolean suspensionEnabled,
    int disciplineOverdueDays,
    int disciplineViolationCount,
    int disciplineWindowMonths) {

  /**
   * Giá trị {@code scheduleId} lưu trên hóa đơn khi lúc chốt chưa có phiên bản cấu hình nào: hóa đơn
   * dùng {@link #DEFAULT}. Phân biệt với hóa đơn cũ trước bản 3 ({@code scheduleId = null}, chưa có
   * snapshot).
   */
  public static final String DEFAULT_SCHEDULE_ID = "DEFAULT";

  /** Thời gian đóng tối thiểu mặc định của các phiên bản "ngày X trong tháng" lưu trước khi có trường này. */
  private static final int LEGACY_MONTH_DAY_MIN_PAYMENT_DAYS = 3;

  /**
   * Mặc định theo quy định KTX IUH: chốt 00:00 ngày 01, hạn 9 ngày sau ngày chốt lúc 23:59 (hết ngày 10),
   * ân hạn 5 ngày (tới ngày 15), nhắc trước hạn 72 giờ, cảnh báo cuối trước khi hết ân hạn 48 giờ, nhắc
   * nợ 08:00 mỗi ngày, đề nghị kỷ luật khi quá hạn 30 ngày hoặc sinh viên có 3 lỗi trong 12 tháng.
   */
  public static final RoomUtilityPolicy DEFAULT =
      new RoomUtilityPolicy(1, 0, null, 23, 59, 9, null, 72, 8, 5, 48, true, 30, 3, 12);

  /** Đọc quy tắc từ một phiên bản cấu hình; trường null lấy theo {@link #DEFAULT}. */
  public static RoomUtilityPolicy of(RoomUtilitySchedule s) {
    if (s == null) return DEFAULT;
    var d = DEFAULT;
    return new RoomUtilityPolicy(
        s.getCloseDay(),
        s.getCloseHour(),
        s.getDueDayOfMonth(),
        s.getDueHour(),
        or(s.getDueMinute(), 0),
        s.getPaymentDays(),
        lateIssueMinimum(s),
        or(s.getDueSoonWarningHours(), d.dueSoonWarningHours()),
        or(s.getDailyReminderHour(), d.dailyReminderHour()),
        or(s.getGracePeriodDays(), d.gracePeriodDays()),
        or(s.getFinalWarningHoursBeforeGraceEnd(), d.finalWarningHoursBeforeGraceEnd()),
        s.getSuspensionEnabled() == null ? d.suspensionEnabled() : s.getSuspensionEnabled(),
        or(s.getDisciplineOverdueDays(), d.disciplineOverdueDays()),
        or(s.getDisciplineViolationCount(), d.disciplineViolationCount()),
        or(s.getDisciplineWindowMonths(), d.disciplineWindowMonths()));
  }

  /**
   * Phiên bản kiểu "ngày X trong tháng" luôn có thời gian đóng tối thiểu (mặc định 3 ngày nếu chưa lưu); phiên
   * bản tính hạn theo số ngày kể từ ngày chốt không có, phát hành trễ thì tính lại số ngày đó từ ngày phát hành.
   */
  private static Integer lateIssueMinimum(RoomUtilitySchedule s) {
    if (s.getMinPaymentDays() != null) return s.getMinPaymentDays();
    return s.getDueDayOfMonth() != null ? LEGACY_MONTH_DAY_MIN_PAYMENT_DAYS : null;
  }

  /** Giá trị cấu hình; null thì dùng mặc định. */
  private static int or(Integer value, int fallback) {
    return value == null ? fallback : value;
  }
}
