package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import org.springframework.http.HttpStatus;

/**
 * Lý do một phòng chốt/phát hành được hoặc chưa. Dùng chung cho: lỗi API (mã {@link #code()} để
 * frontend hiển thị đúng lý do), cảnh báo gửi BQL khi chốt tự động thất bại, và màn trạng thái chốt
 * của từng phòng. Thông điệp có thể nhận tham số (ví dụ ngày bắt đầu kỳ còn thiếu giá).
 */
public enum RoomClosingIssue {
  READY("Sẵn sàng chốt theo lịch"),
  NO_MEMBERS("Phòng chưa có sinh viên ở"),
  NOT_CHECKED_IN("Sinh viên trong phòng chưa hoàn tất nhận phòng"),
  NO_START("Phòng chưa có mốc đầu kỳ điện nước"),
  NO_REPRESENTATIVE("Phòng chưa có trưởng phòng (người đại diện đóng tiền)"),
  NO_SCHEDULE("Chưa có lịch chốt điện nước có hiệu lực"),
  AUTO_ISSUE_OFF("Tự động phát hành đang tắt, BQL cần chốt thủ công"),
  MISSING_TARIFF("Chưa có giá điện và giá nước áp dụng cho kỳ bắt đầu ngày %s"),
  MISSING_ELECTRICITY_TARIFF("Chưa có giá điện áp dụng cho kỳ bắt đầu ngày %s"),
  MISSING_WATER_TARIFF("Chưa có giá nước áp dụng cho kỳ bắt đầu ngày %s"),
  MISSING_READINGS("Thiếu hoặc trùng dữ liệu công tơ trong kỳ");

  private final String template;

  /** Lý do chưa chốt được với mẫu thông điệp. */
  RoomClosingIssue(String template) {
    this.template = template;
  }

  /** Mã ổn định gửi cho frontend, ví dụ ROOM_UTILITY_NO_START. */
  public String code() {
    return "ROOM_UTILITY_" + name();
  }

  /** Thông điệp đã điền tham số. */
  public String message(Object... args) {
    return args.length == 0 ? template : String.format(template, args);
  }

  /** Lỗi 409 kèm mã lý do; bộ quét chốt tự động bắt lỗi này để cảnh báo BQL. */
  public ApiException exception(Object... args) {
    return new ApiException(HttpStatus.CONFLICT, message(args), code(), null);
  }
}
