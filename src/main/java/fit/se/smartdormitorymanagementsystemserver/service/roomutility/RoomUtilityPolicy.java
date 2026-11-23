package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilitySchedule;

/**
 * Bộ quy tắc thời gian của một phiên bản cấu hình lịch chốt. Mọi lớp xử lý chỉ đọc quy tắc qua record
 * này, không đọc thẳng entity.
 *
 * @param closeDay ngày chốt chỉ số mỗi tháng (1–28), lúc 00:00
 * @param dueDay ngày thanh toán (1–28), lúc 23:59; không sau ngày chốt thì là ngày của tháng sau
 * @param lateDays số ngày được đóng trễ sau ngày thanh toán; hết số ngày này thì quá hạn
 * @param reminderDays nhắc trước ngày thanh toán bao nhiêu ngày
 */
public record RoomUtilityPolicy(int closeDay, int dueDay, int lateDays, int reminderDays) {

  /**
   * Giá trị {@code scheduleId} lưu trên hóa đơn khi lúc chốt chưa có phiên bản cấu hình nào: hóa đơn
   * dùng {@link #DEFAULT}.
   */
  public static final String DEFAULT_SCHEDULE_ID = "DEFAULT";

  /** Mặc định: chốt ngày 01, thanh toán tới ngày 10, không cho đóng trễ (0 ngày), nhắc trước 3 ngày. */
  public static final RoomUtilityPolicy DEFAULT = new RoomUtilityPolicy(1, 10, 0, 3);

  /** Đọc quy tắc từ một phiên bản cấu hình; chưa có cấu hình thì dùng {@link #DEFAULT}. */
  public static RoomUtilityPolicy of(RoomUtilitySchedule s) {
    if (s == null) return DEFAULT;
    return new RoomUtilityPolicy(s.getCloseDay(), s.getDueDay(), s.getLateDays(), s.getReminderDays());
  }
}
