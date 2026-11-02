package fit.se.smartdormitorymanagementsystemserver.service.iotingest;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Kết quả tiếp nhận một bản tin thiết bị.
 *
 * @param httpStatus mã HTTP trả cho thiết bị gửi qua HTTPS (giữ nguyên như trước khi có MQTT)
 * @param body thân JSON trả cho thiết bị gửi qua HTTPS
 * @param code mã lý do khi bị từ chối, gửi kèm ACK MQTT
 */
public record IotIngestionResult(Outcome outcome, int httpStatus, String body, String code) {

    /** Cách thiết bị xử lý bản ghi trong hàng đợi Flash sau khi nhận kết quả. */
    public enum Outcome {
        /** Đã lưu bền vững: xóa khỏi hàng đợi. */
        ACCEPTED,
        /** Đã xử lý ở lần gửi trước: xóa khỏi hàng đợi, không xử lý lại. */
        DUPLICATE,
        /** Lỗi dữ liệu/thiết bị, gửi lại cũng vô ích: xóa khỏi hàng đợi. */
        REJECTED,
        /** Lỗi tạm thời phía server: giữ bản ghi để gửi lại. */
        RETRYABLE
    }

    /** Kết quả theo mã HTTP: 2xx đã lưu, 4xx bị từ chối, còn lại là lỗi tạm thời cần gửi lại. */
    public static IotIngestionResult fromHttpStatus(int status, String body) {
        Outcome outcome = status >= 200 && status < 300 ? Outcome.ACCEPTED
                : status >= 400 && status < 500 ? Outcome.REJECTED
                : Outcome.RETRYABLE;
        return new IotIngestionResult(outcome, status, body,
                outcome == Outcome.REJECTED ? "IOT_SERVICE_REJECTED_" + status : null);
    }

    /** Bản tin đã xử lý trước đó; trả lại đúng phản hồi của lần đầu. */
    public static IotIngestionResult duplicate(int status, String body) {
        return new IotIngestionResult(Outcome.DUPLICATE, status, body, null);
    }

    /** Bản tin bị từ chối kèm mã lý do gửi trong ACK. */
    public static IotIngestionResult rejected(int status, String body, String code) {
        return new IotIngestionResult(Outcome.REJECTED, status, body, code);
    }

    /** Trả về cho thiết bị gửi qua HTTPS. Bản tin trùng trả lại đúng phản hồi của lần đầu. */
    public ResponseEntity<String> toResponseEntity() {
        return ResponseEntity.status(httpStatus).contentType(MediaType.APPLICATION_JSON).body(body);
    }
}
