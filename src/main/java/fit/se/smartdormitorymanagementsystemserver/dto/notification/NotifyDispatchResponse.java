package fit.se.smartdormitorymanagementsystemserver.dto.notification;

/** Kết quả gửi thông báo: mã nguồn và số người nhận. */
public record NotifyDispatchResponse(String sourceId, int recipientCount) {
}
