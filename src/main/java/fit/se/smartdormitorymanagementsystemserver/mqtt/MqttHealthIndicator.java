package fit.se.smartdormitorymanagementsystemserver.mqtt;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Trạng thái kết nối broker trong {@code /actuator/health}. Mất broker báo UNKNOWN (không phải DOWN): thiết bị
 * vẫn gửi được qua HTTPS dự phòng nên Backend không bị coi là hỏng và không bị rollback khi deploy.
 */
@Component("mqtt")
@ConditionalOnProperty(prefix = "app.mqtt", name = "enabled", havingValue = "true")
public class MqttHealthIndicator implements HealthIndicator {
    private final MqttTelemetryGateway gateway;

    /** Tạo health indicator đọc trạng thái kết nối của gateway MQTT. */
    public MqttHealthIndicator(MqttTelemetryGateway gateway) {
        this.gateway = gateway;
    }

    /** UP khi đang kết nối broker; UNKNOWN khi mất kết nối (không kéo trạng thái chung xuống DOWN). */
    @Override
    public Health health() {
        return gateway.isConnected() ? Health.up().build() : Health.unknown().withDetail("broker", "disconnected").build();
    }
}
