package fit.se.smartdormitorymanagementsystemserver.mqtt;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.service.iotingest.IotIngestionResult;
import fit.se.smartdormitorymanagementsystemserver.service.iotingest.IotTelemetryIngestionService;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Xử lý một bản tin MQTT của thiết bị và tạo ACK ứng dụng.
 *
 * <p>ACK chỉ được tạo khi kết quả đã chắc chắn: {@code ACCEPTED} (đã lưu bền vững), {@code DUPLICATE}
 * (đã xử lý trước đó) hoặc {@code REJECTED} (gửi lại vô ích). Lỗi tạm thời không có ACK để thiết bị giữ bản ghi
 * trong Flash và gửi lại (qua MQTT hoặc HTTPS dự phòng).
 */
@Component
@ConditionalOnProperty(prefix = "app.mqtt", name = "enabled", havingValue = "true")
public class MqttTelemetryHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(MqttTelemetryHandler.class);

    /** ACK cần publish về thiết bị. */
    public record Ack(String topic, byte[] payload) {}

    private final IotTelemetryIngestionService ingestionService;
    private final MqttBrokerProperties properties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** Tạo bộ xử lý dùng luồng tiếp nhận chung với đường HTTPS. */
    public MqttTelemetryHandler(IotTelemetryIngestionService ingestionService, MqttBrokerProperties properties) {
        this.ingestionService = ingestionService;
        this.properties = properties;
    }

    /**
     * Xử lý một bản tin thiết bị.
     *
     * @param topic topic đã phân tích (bản tin đi lên hoặc trạng thái)
     * @param payload nội dung bản tin (JSON)
     * @return ACK cần gửi lại thiết bị; rỗng khi không cần ACK (trạng thái, heartbeat không có messageId, lỗi tạm thời)
     */
    public Optional<Ack> handle(MqttDeviceTopic topic, byte[] payload) {
        if (topic.isStatus()) {
            handleStatus(topic.deviceId(), payload);
            return Optional.empty();
        }
        if (payload.length > properties.getMaxPayloadBytes()) {
            LOGGER.warn("Từ chối bản tin MQTT {} byte của {}: vượt giới hạn", payload.length, topic.deviceId());
            return Optional.empty();
        }

        ObjectNode body;
        try {
            JsonNode parsed = objectMapper.readTree(payload);
            if (!(parsed instanceof ObjectNode node)) {
                LOGGER.warn("Từ chối bản tin MQTT của {}: payload không phải JSON object", topic.deviceId());
                return Optional.empty();
            }
            body = node;
        } catch (Exception exception) {
            LOGGER.warn("Từ chối bản tin MQTT của {}: JSON không hợp lệ", topic.deviceId());
            return Optional.empty();
        }

        String messageId = body.path("messageId").asText(null);
        String payloadDeviceId = body.path("deviceId").asText(null);
        if (payloadDeviceId == null || payloadDeviceId.isBlank()) {
            body.put("deviceId", topic.deviceId());
        } else if (!payloadDeviceId.equals(topic.deviceId())) {
            LOGGER.warn("Từ chối bản tin MQTT: deviceId {} không khớp topic của {}", payloadDeviceId, topic.deviceId());
            return ack(topic.deviceId(), messageId, IotIngestionResult.Outcome.REJECTED, "DEVICE_MISMATCH");
        }

        IotIngestionResult result;
        try {
            result = ingestionService.ingest(topic.kind(), body.toString());
        } catch (ApiException exception) {
            String code = exception.getStatus() == HttpStatus.UNPROCESSABLE_ENTITY ? "DEVICE_NOT_READY" : "INVALID_PAYLOAD";
            LOGGER.warn("Từ chối bản tin MQTT {} của {}: {}", messageId, topic.deviceId(), exception.getMessage());
            return ack(topic.deviceId(), messageId, IotIngestionResult.Outcome.REJECTED, code);
        }
        if (result.outcome() == IotIngestionResult.Outcome.RETRYABLE) {
            LOGGER.warn("Chưa lưu được bản tin MQTT {} của {} (HTTP {}), chờ thiết bị gửi lại",
                    messageId, topic.deviceId(), result.httpStatus());
            return Optional.empty();
        }
        return ack(topic.deviceId(), messageId, result.outcome(), result.code());
    }

    /** Cập nhật trạng thái kết nối của thiết bị từ bản tin {@code online}/{@code offline} (gồm LWT). */
    private void handleStatus(String deviceId, byte[] payload) {
        String status = new String(payload, StandardCharsets.UTF_8).trim();
        if ("online".equalsIgnoreCase(status) || "offline".equalsIgnoreCase(status)) {
            ingestionService.updatePresence(deviceId, "online".equalsIgnoreCase(status));
            LOGGER.info("Thiết bị {} {}", deviceId, status.toLowerCase());
        }
    }

    /** Tạo ACK JSON {@code {messageId, status, code?, receivedAt}}; không có messageId thì không ACK. */
    private Optional<Ack> ack(String deviceId, String messageId, IotIngestionResult.Outcome outcome, String code) {
        if (messageId == null || messageId.isBlank()) return Optional.empty();
        var json = new LinkedHashMap<String, Object>();
        json.put("messageId", messageId);
        json.put("status", outcome.name());
        if (code != null) json.put("code", code);
        json.put("receivedAt", OffsetDateTime.now(ZoneOffset.UTC).toString());
        try {
            return Optional.of(new Ack(MqttDeviceTopic.ackTopic(properties.getTopicPrefix(), deviceId),
                    objectMapper.writeValueAsBytes(json)));
        } catch (Exception exception) {
            LOGGER.error("Không tạo được ACK cho {}: {}", messageId, exception.getMessage());
            return Optional.empty();
        }
    }
}
