package fit.se.smartdormitorymanagementsystemserver.service.iotingest;

import java.util.Locale;
import java.util.Optional;

/** Loại bản tin thiết bị IoT gửi lên; dùng chung cho đường HTTPS và MQTT. */
public enum IotTelemetryKind {
    EMERGENCY("emergency", 0),
    RECOVERY("recovery", 0),
    HOURLY("hourly", 1),
    HEARTBEAT("heartbeat", 2);

    private final String segment;
    private final int priority;

    /** Loại bản tin với đoạn đường dẫn/topic và độ ưu tiên xử lý. */
    IotTelemetryKind(String segment, int priority) {
        this.segment = segment;
        this.priority = priority;
    }

    /** Đoạn đường dẫn ở IoT Service và đoạn cuối topic MQTT ({@code .../up/hourly}). */
    public String segment() {
        return segment;
    }

    /** Số nhỏ xử lý trước: sự cố an toàn không phải xếp sau số đo giờ đang gửi bù. */
    public int priority() {
        return priority;
    }

    /** Loại bản tin theo tên đoạn (không phân biệt hoa thường); rỗng nếu không hỗ trợ. */
    public static Optional<IotTelemetryKind> fromSegment(String value) {
        if (value == null) return Optional.empty();
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        for (IotTelemetryKind kind : values()) {
            if (kind.segment.equals(normalized)) return Optional.of(kind);
        }
        return Optional.empty();
    }
}
