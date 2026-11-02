package fit.se.smartdormitorymanagementsystemserver.service.iotingest;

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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Luồng tiếp nhận bản tin thiết bị IoT dùng chung cho HTTPS ({@code /iot/telemetry/*}) và MQTT: kiểm tra thiết
 * bị đã đăng ký và gán phòng, bổ sung phòng/số người ở, cập nhật lần liên lạc gần nhất, chống trùng theo
 * {@code messageId}, rồi chuyển tiếp sang IoT Service (recovery thì tự đóng sự cố của phòng).
 */
@Service
public class IotTelemetryIngestionService {
    private static final Logger LOGGER = LoggerFactory.getLogger(IotTelemetryIngestionService.class);
    private static final String RECOVERY_BODY =
            "{\"status\":\"SUCCESS\",\"message\":\"Đã ghi nhận tín hiệu phục hồi và tự động giải quyết sự cố\"}";

    private final HttpClient httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final String iotBaseUrl;
    private final String expectedDeviceKey;
    private final IotDeviceRepository iotDeviceRepository;
    private final ResidencyRecordRepository residencyRecordRepository;
    private final IotIncidentService iotIncidentService;
    private final IotMessageReceiptService receiptService;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    /** Tạo luồng tiếp nhận với địa chỉ IoT Service và khóa thiết bị dùng chung. */
    public IotTelemetryIngestionService(
            @Value("${app.iot.base-url}") String iotBaseUrl,
            @Value("${app.iot.device-key}") String expectedDeviceKey,
            IotDeviceRepository iotDeviceRepository,
            ResidencyRecordRepository residencyRecordRepository,
            IotIncidentService iotIncidentService,
            IotMessageReceiptService receiptService) {
        this.iotBaseUrl = iotBaseUrl.replaceAll("/+$", "");
        this.expectedDeviceKey = expectedDeviceKey;
        this.iotDeviceRepository = iotDeviceRepository;
        this.residencyRecordRepository = residencyRecordRepository;
        this.iotIncidentService = iotIncidentService;
        this.receiptService = receiptService;
    }

    /** Khóa {@code X-Device-Key} của đường HTTPS có khớp khóa cấu hình không. */
    public boolean isValidDeviceKey(String key) {
        return key != null && key.equals(expectedDeviceKey);
    }

    /**
     * Tiếp nhận một bản tin.
     *
     * @throws ApiException payload không phải JSON object, thiếu {@code deviceId}, thiết bị chưa đăng ký hoặc
     *     chưa gán phòng (giữ nguyên mã lỗi HTTP như trước khi tách khỏi controller)
     */
    public IotIngestionResult ingest(IotTelemetryKind kind, String rawPayload) {
        String source = kind == IotTelemetryKind.HEARTBEAT && (rawPayload == null || rawPayload.isBlank())
                ? "{}" : rawPayload;
        ObjectNode payload = validateAndEnrichTelemetry(source);
        String deviceId = payload.path("deviceId").asText();
        updateDevicePing(deviceId, IotDeviceStatus.ONLINE);

        String messageId = payload.path("messageId").asText(null);
        boolean tracked = receiptService.isValidMessageId(messageId);
        if (tracked) {
            var receipt = receiptService.find(deviceId, messageId);
            if (receipt.isPresent()) {
                LOGGER.info("Bỏ qua bản tin IoT trùng {} của thiết bị {}", messageId, deviceId);
                return IotIngestionResult.duplicate(receipt.get().getHttpStatus(), receipt.get().getResponseBody());
            }
        }

        String json = write(payload);
        IotIngestionResult result = kind == IotTelemetryKind.RECOVERY
                ? recover(payload)
                : forwardPost(iotBaseUrl + "/api/sdms/v1/iot/telemetry/" + kind.segment(), json);
        if (tracked && result.outcome() == IotIngestionResult.Outcome.ACCEPTED) {
            receiptService.record(deviceId, messageId, kind, result);
        }
        return result;
    }

    /** Trạng thái kết nối từ topic {@code status} MQTT (gồm LWT {@code offline} broker phát khi thiết bị mất). */
    public void updatePresence(String deviceId, boolean online) {
        updateDevicePing(deviceId, online ? IotDeviceStatus.ONLINE : IotDeviceStatus.OFFLINE);
    }

    /**
     * Kiểm tra payload là JSON object, thiết bị đã đăng ký và đã gán phòng; điền phòng, tòa, tầng và số người
     * đang ở vào payload.
     *
     * @throws ApiException 400 nếu payload sai/thiếu deviceId, 422 nếu thiết bị chưa đăng ký hoặc chưa gán phòng
     */
    private ObjectNode validateAndEnrichTelemetry(String rawPayload) {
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
            if (device.roomId() != null) {
                payload.put("roomId", device.roomId());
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
            return payload;
        } catch (ApiException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Payload telemetry JSON không hợp lệ");
        }
    }

    /** Ghi trạng thái thiết bị; ONLINE thì cập nhật cả lần liên lạc gần nhất. Lỗi chỉ ghi log, không chặn bản tin. */
    private void updateDevicePing(String deviceId, IotDeviceStatus status) {
        try {
            if (deviceId != null && !deviceId.isBlank()) {
                iotDeviceRepository.findByDeviceId(deviceId).ifPresent(device -> {
                    if (status == IotDeviceStatus.ONLINE) {
                        device.setLastPingAt(OffsetDateTime.now(ZoneOffset.UTC));
                        device.setPhysicalInstalled(true);
                    }
                    device.setStatus(status);
                    iotDeviceRepository.save(device);
                });
            }
        } catch (Exception e) {
            LOGGER.debug("Không thể cập nhật trạng thái thiết bị {}: {}", deviceId, e.getMessage());
        }
    }

    /** Bản tin phục hồi: tự đóng sự cố đang mở của phòng, luôn trả thành công cho thiết bị. */
    private IotIngestionResult recover(ObjectNode payload) {
        // Auto-resolve any active incident for reported room
        try {
            String roomCode = payload.path("roomCode").asText(null);
            String incidentType = payload.path("type").asText(null);
            String reason = payload.path("reason").asText("Thiết bị ESP32 gửi tín hiệu phục hồi an toàn");
            if (roomCode != null) {
                iotIncidentService.autoResolveByRoom(roomCode, incidentType, reason);
            }
        } catch (Exception e) {
            LOGGER.error("Lỗi khi xử lý payload recovery: {}", e.getMessage());
        }
        return IotIngestionResult.fromHttpStatus(HttpStatus.OK.value(), RECOVERY_BODY);
    }

    /** Chuyển tiếp bản tin sang IoT Service; không kết nối được thì trả 502 (lỗi tạm thời). */
    private IotIngestionResult forwardPost(String targetUrl, String jsonBody) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(targetUrl))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .header("X-Device-Key", expectedDeviceKey)
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody != null ? jsonBody : "{}"))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            return IotIngestionResult.fromHttpStatus(response.statusCode(), response.body());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            LOGGER.error("Giao tiếp với IoT Service bị gián đoạn: {}", exception.getMessage());
            return IotIngestionResult.fromHttpStatus(HttpStatus.BAD_GATEWAY.value(),
                    "{\"status\":502,\"error\":\"Bad Gateway\",\"message\":\"Giao tiếp với IoT service bị gián đoạn\"}");
        } catch (IOException exception) {
            LOGGER.error("Không thể kết nối đến IoT Service tại {}: {}", targetUrl, exception.getMessage());
            return IotIngestionResult.fromHttpStatus(HttpStatus.BAD_GATEWAY.value(),
                    "{\"status\":502,\"error\":\"Bad Gateway\",\"message\":\"Không thể kết nối đến dịch vụ IoT nội bộ\"}");
        }
    }

    /** Chuyển payload về chuỗi JSON để chuyển tiếp. */
    private String write(ObjectNode payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Payload telemetry JSON không hợp lệ");
        }
    }
}
