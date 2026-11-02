package fit.se.smartdormitorymanagementsystemserver.models;

import java.time.Instant;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Biên nhận một bản tin thiết bị đã được tiếp nhận bền vững, khóa theo {@code deviceId:messageId}. Thiết bị
 * gửi lại cùng {@code messageId} (mất ACK, đổi MQTT sang HTTPS) sẽ nhận lại kết quả cũ thay vì xử lý lần hai.
 */
@Data
@Document(collection = "iot_message_receipts")
public class IotMessageReceipt {
    @Id
    private String id;
    private String deviceId;
    private String messageId;
    private String kind;
    private int httpStatus;
    private String responseBody;

    @Indexed(name = "receipt_ttl", expireAfter = "7d")
    private Instant receivedAt;

    /** Khóa biên nhận {@code deviceId:messageId}. */
    public static String key(String deviceId, String messageId) {
        return deviceId + ":" + messageId;
    }
}
