package fit.se.smartdormitorymanagementsystemserver.mqtt;

import fit.se.smartdormitorymanagementsystemserver.service.iotingest.IotTelemetryKind;
import java.util.Optional;

/**
 * Topic của một thiết bị: {@code {prefix}/devices/{deviceId}/up/{kind}} (bản tin đi lên) hoặc
 * {@code {prefix}/devices/{deviceId}/status} (online/offline, gồm LWT).
 *
 * @param kind loại bản tin; {@code null} với topic status
 */
public record MqttDeviceTopic(String deviceId, IotTelemetryKind kind) {

    /** Topic trạng thái online/offline (không mang bản tin số đo). */
    public boolean isStatus() {
        return kind == null;
    }

    /**
     * Tách {@code deviceId} và loại bản tin từ tên topic.
     *
     * @param prefix tiền tố topic cấu hình, ví dụ {@code sdms/v1}
     * @param topic tên topic nhận được từ broker
     * @return topic đã phân tích; rỗng nếu sai định dạng, deviceId không hợp lệ hoặc loại bản tin không hỗ trợ
     */
    public static Optional<MqttDeviceTopic> parse(String prefix, String topic) {
        String head = prefix + "/devices/";
        if (topic == null || !topic.startsWith(head)) return Optional.empty();
        String[] parts = topic.substring(head.length()).split("/", -1);
        if (parts.length == 0 || !parts[0].matches("[A-Za-z0-9_-]{1,50}")) return Optional.empty();
        if (parts.length == 2 && "status".equals(parts[1])) return Optional.of(new MqttDeviceTopic(parts[0], null));
        if (parts.length == 3 && "up".equals(parts[1])) {
            return IotTelemetryKind.fromSegment(parts[2]).map(kind -> new MqttDeviceTopic(parts[0], kind));
        }
        return Optional.empty();
    }

    /** Bộ lọc subscribe mọi bản tin đi lên của mọi thiết bị: {@code {prefix}/devices/+/up/+}. */
    public static String uplinkFilter(String prefix) {
        return prefix + "/devices/+/up/+";
    }

    /** Bộ lọc subscribe trạng thái của mọi thiết bị: {@code {prefix}/devices/+/status}. */
    public static String statusFilter(String prefix) {
        return prefix + "/devices/+/status";
    }

    /** Topic Backend gửi ACK ứng dụng cho một thiết bị: {@code {prefix}/devices/{deviceId}/ack}. */
    public static String ackTopic(String prefix, String deviceId) {
        return prefix + "/devices/" + deviceId + "/ack";
    }
}
