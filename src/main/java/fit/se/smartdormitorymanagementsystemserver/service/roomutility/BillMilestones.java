package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import java.time.Instant;

/**
 * Các mốc thời gian của một hóa đơn, tính một lần lúc phát hành.
 *
 * @param dueSoonAt bắt đầu nhắc sắp hết hạn
 * @param dueAt hạn đóng
 * @param finalWarningAt cảnh báo cuối trước khi hết ân hạn
 * @param graceEndsAt hết ân hạn: ghi lỗi, đề nghị tạm ngưng; cũng là hạn cuối gửi báo cáo
 * @param disciplineAt đề nghị kỷ luật cả phòng vì quá hạn quá lâu
 */
public record BillMilestones(
    Instant dueSoonAt,
    Instant dueAt,
    Instant finalWarningAt,
    Instant graceEndsAt,
    Instant disciplineAt) {}
