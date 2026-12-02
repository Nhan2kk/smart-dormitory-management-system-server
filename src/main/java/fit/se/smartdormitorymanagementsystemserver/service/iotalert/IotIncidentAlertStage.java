package fit.se.smartdormitorymanagementsystemserver.service.iotalert;

/**
 * Lượt thông báo của một sự cố IoT. Mỗi lượt có khóa nguồn riêng: thông báo được ghi theo khóa
 * nguồn + người nhận nên cập nhật lặp lại cùng một lượt không tạo thông báo trùng, còn lượt nâng
 * lên mức nguy hiểm vẫn gửi được thông báo mới.
 */
public enum IotIncidentAlertStage {
    /** Lần đầu phát hiện sự cố (hoặc gửi lại sau lần gửi lỗi). */
    NEW(""),
    /** Sự cố đang mở chuyển lên mức nguy hiểm sau khi đã thông báo. */
    ESCALATED(":ESCALATED");

    private final String sourceSuffix;

    IotIncidentAlertStage(String sourceSuffix) {
        this.sourceSuffix = sourceSuffix;
    }

    /** Khóa nguồn của thông báo cho sự kiện gốc của sự cố. */
    public String sourceId(String eventId) {
        return eventId + sourceSuffix;
    }
}
