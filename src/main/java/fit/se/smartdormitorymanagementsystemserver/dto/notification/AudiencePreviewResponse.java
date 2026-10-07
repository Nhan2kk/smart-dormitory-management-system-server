package fit.se.smartdormitorymanagementsystemserver.dto.notification;

/** Số người sẽ nhận thông báo với phạm vi đã chọn (chưa gửi gì). */
public record AudiencePreviewResponse(int recipientCount, int studentCount, int staffCount) {
}
