package fit.se.smartdormitorymanagementsystemserver.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fit.se.smartdormitorymanagementsystemserver.enums.IotDeviceStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.IotDevice;
import fit.se.smartdormitorymanagementsystemserver.repository.IotDeviceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.ResidencyRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.service.IotIncidentService;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/iot/telemetry", "/iot"})
public class ServerIotTelemetryController {
    private static final Logger LOGGER = LoggerFactory.getLogger(ServerIotTelemetryController.class);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final String iotBaseUrl;
    private final String expectedDeviceKey;
    private final IotDeviceRepository iotDeviceRepository;
    private final ResidencyRecordRepository residencyRecordRepository;
    private final IotIncidentService iotIncidentService;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    public ServerIotTelemetryController(
            @Value("${app.iot.base-url}") String iotBaseUrl,
            @Value("${app.iot.device-key}") String expectedDeviceKey,
            IotDeviceRepository iotDeviceRepository,
            ResidencyRecordRepository residencyRecordRepository,
            IotIncidentService iotIncidentService) {
        this.iotBaseUrl = iotBaseUrl.replaceAll("/+$", "");
        this.expectedDeviceKey = expectedDeviceKey;
        this.iotDeviceRepository = iotDeviceRepository;
        this.residencyRecordRepository = residencyRecordRepository;
        this.iotIncidentService = iotIncidentService;
    }

    @PostMapping({"/hourly", "/readings"})
    public ResponseEntity<String> receiveAndForwardHourlyTelemetry(
            @RequestHeader(value = "X-Device-Key", required = false) String deviceKey,
            @RequestBody String rawPayload) {

        if (!isValidDeviceKey(deviceKey)) {
            LOGGER.warn("Từ chối gói tin IoT: X-Device-Key không hợp lệ hoặc thiếu header.");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Khóa thiết bị X-Device-Key không hợp lệ hoặc bị thiếu\"}");
        }

        rawPayload = validateAndEnrichTelemetry(rawPayload);
        updateDevicePingFromPayload(rawPayload);

        String targetUrl = iotBaseUrl + "/api/sdms/v1/iot/telemetry/hourly";
        return forwardPost(targetUrl, rawPayload);
    }

    @PostMapping({"/heartbeat", "/ping"})
    public ResponseEntity<String> receiveHeartbeat(
            @RequestHeader(value = "X-Device-Key", required = false) String deviceKey,
            @RequestBody(required = false) String rawPayload) {

        if (!isValidDeviceKey(deviceKey)) {
            LOGGER.warn("Từ chối Heartbeat IoT: X-Device-Key không hợp lệ");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Khóa thiết bị không hợp lệ\"}");
        }

        // Heartbeat chỉ cập nhật lastPingAt/lastSeenAt, không lưu telemetry
        rawPayload = validateAndEnrichTelemetry(
                rawPayload != null && !rawPayload.isBlank() ? rawPayload : "{}");
        updateDevicePingFromPayload(rawPayload);

        String targetUrl = iotBaseUrl + "/api/sdms/v1/iot/telemetry/heartbeat";
        return forwardPost(targetUrl, rawPayload != null ? rawPayload : "{}");
    }

    @PostMapping("/emergency")
    public ResponseEntity<String> receiveEmergency(
            @RequestHeader(value = "X-Device-Key", required = false) String deviceKey,
            @RequestBody String rawPayload) {

        if (!isValidDeviceKey(deviceKey)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Khóa thiết bị không hợp lệ\"}");
        }

        rawPayload = validateAndEnrichTelemetry(rawPayload);
        updateDevicePingFromPayload(rawPayload);

        String targetUrl = iotBaseUrl + "/api/sdms/v1/iot/telemetry/emergency";
        return forwardPost(targetUrl, rawPayload);
    }

    @PostMapping("/recovery")
    public ResponseEntity<String> receiveRecovery(
            @RequestHeader(value = "X-Device-Key", required = false) String deviceKey,
            @RequestBody String rawPayload) {

        if (!isValidDeviceKey(deviceKey)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Khóa thiết bị không hợp lệ\"}");
        }

        rawPayload = validateAndEnrichTelemetry(rawPayload);
        updateDevicePingFromPayload(rawPayload);

        // Auto-resolve any active incident for reported room
        try {
            JsonNode root = objectMapper.readTree(rawPayload);
            String roomCode = root.path("roomCode").asText(null);
            String incidentType = root.path("type").asText(null);
            String reason = root.path("reason").asText("Thiết bị ESP32 gửi tín hiệu phục hồi an toàn");
            if (roomCode != null) {
                iotIncidentService.autoResolveByRoom(roomCode, incidentType, reason);
            }
        } catch (Exception e) {
            LOGGER.error("Lỗi khi xử lý payload recovery: {}", e.getMessage());
        }

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"status\":\"SUCCESS\",\"message\":\"Đã ghi nhận tín hiệu phục hồi và tự động giải quyết sự cố\"}");
    }

    private boolean isValidDeviceKey(String key) {
        return key != null && key.equals(expectedDeviceKey);
    }

    private String validateAndEnrichTelemetry(String rawPayload) {
        try {
            JsonNode parsed = objectMapper.readTree(rawPayload);
            if (!(parsed instanceof ObjectNode payload)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Payload telemetry phải là JSON object");
            }
            String deviceId = payload.path("deviceId").asText(null);
            if (deviceId == null || deviceId.isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "deviceId không được để trống");
            }
            IotDevice device = iotDeviceRepository.findByDeviceId(deviceId)
                    .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                            "Thiết bị IoT chưa đăng ký: " + deviceId));
            if (device.getRoomCode() == null || device.getRoomCode().isBlank()) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Thiết bị chưa được gán phòng: " + deviceId);
            }
            payload.put("roomCode", device.getRoomCode());
            if (device.getRoomId() != null) {
                payload.put("roomId", device.getRoomId());
            }
            if (device.getBuildingCode() != null) {
                payload.put("buildingCode", device.getBuildingCode());
            }
            if (device.getFloor() != null) {
                payload.put("floor", device.getFloor());
            }
            int occupantsCount = residencyRecordRepository
                    .findActiveStudentIdsByRoomCode(device.getRoomCode()).size();
            payload.put("occupantsCount", occupantsCount);
            return objectMapper.writeValueAsString(payload);
        } catch (ApiException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Payload telemetry JSON không hợp lệ");
        }
    }

    private void updateDevicePingFromPayload(String rawPayload) {
        try {
            JsonNode node = objectMapper.readTree(rawPayload);
            String deviceId = node.path("deviceId").asText(null);
            if (deviceId != null && !deviceId.isBlank()) {
                Optional<IotDevice> devOpt = iotDeviceRepository.findByDeviceId(deviceId);
                if (devOpt.isPresent()) {
                    IotDevice dev = devOpt.get();
                    dev.setLastPingAt(OffsetDateTime.now(ZoneOffset.UTC));
                    dev.setStatus(IotDeviceStatus.ONLINE);
                    dev.setPhysicalInstalled(true);
                    iotDeviceRepository.save(dev);
                }
            }
        } catch (Exception e) {
            LOGGER.debug("Không thể parse deviceId để cập nhật lastPingAt: {}", e.getMessage());
        }
    }

    private ResponseEntity<String> forwardPost(String targetUrl, String jsonBody) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(targetUrl))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .header("X-Device-Key", expectedDeviceKey)
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody != null ? jsonBody : "{}"))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            return ResponseEntity.status(response.statusCode())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(response.body());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            LOGGER.error("Giao tiếp với IoT Service bị gián đoạn: {}", exception.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"status\":502,\"error\":\"Bad Gateway\",\"message\":\"Giao tiếp với IoT service bị gián đoạn\"}");
        } catch (IOException exception) {
            LOGGER.error("Không thể kết nối đến IoT Service tại {}: {}", targetUrl, exception.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"status\":502,\"error\":\"Bad Gateway\",\"message\":\"Không thể kết nối đến dịch vụ IoT nội bộ\"}");
        }
    }
}
