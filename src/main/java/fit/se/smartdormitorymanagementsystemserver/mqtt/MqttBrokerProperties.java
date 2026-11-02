package fit.se.smartdormitorymanagementsystemserver.mqtt;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/** Cấu hình kết nối Mosquitto của Backend ({@code app.mqtt.*}). Tắt mặc định: hệ thống chạy như chỉ có HTTPS. */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "app.mqtt")
public class MqttBrokerProperties {
    private boolean enabled = false;

    /** Listener nội bộ của broker trong mạng Compose, ví dụ {@code tcp://mosquitto:1883}. */
    private String url = "tcp://localhost:1883";

    private String username;
    private String password;

    /** Cố định để broker giữ phiên (và bản tin QoS 1) khi Backend khởi động lại. */
    @Pattern(regexp = "[A-Za-z0-9_-]{1,64}")
    private String clientId = "sdms-backend";

    @Pattern(regexp = "[A-Za-z0-9_/-]{1,64}")
    private String topicPrefix = "sdms/v1";

    /** Broker giữ phiên bao lâu khi Backend mất kết nối (mặc định 7 ngày). */
    @Min(0)
    private long sessionExpirySeconds = 604_800;

    @Min(10)
    @Max(600)
    private int keepAliveSeconds = 60;

    @Min(1)
    @Max(16)
    private int workerThreads = 2;

    @Min(256)
    @Max(65_536)
    private int maxPayloadBytes = 4096;
}
