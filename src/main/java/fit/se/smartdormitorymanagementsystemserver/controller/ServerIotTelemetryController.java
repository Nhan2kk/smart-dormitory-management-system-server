package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.service.iotingest.IotTelemetryIngestionService;
import fit.se.smartdormitorymanagementsystemserver.service.iotingest.IotTelemetryKind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Đầu nhận HTTPS của ESP32 (đường chính trước khi có MQTT, nay là đường dự phòng). */
@RestController
@RequestMapping({"/iot/telemetry", "/iot"})
public class ServerIotTelemetryController {
    private static final Logger LOGGER = LoggerFactory.getLogger(ServerIotTelemetryController.class);

    private final IotTelemetryIngestionService ingestionService;

    /** Tạo controller dùng luồng tiếp nhận chung với MQTT. */
    public ServerIotTelemetryController(IotTelemetryIngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    /** Nhận số đo giờ của thiết bị và chuyển sang IoT Service. */
    @PostMapping({"/hourly", "/readings"})
    public ResponseEntity<String> receiveAndForwardHourlyTelemetry(
            @RequestHeader(value = "X-Device-Key", required = false) String deviceKey,
            @RequestBody String rawPayload) {

        if (!ingestionService.isValidDeviceKey(deviceKey)) {
            LOGGER.warn("Từ chối gói tin IoT: X-Device-Key không hợp lệ hoặc thiếu header.");
            return unauthorized("Khóa thiết bị X-Device-Key không hợp lệ hoặc bị thiếu");
        }
        return ingestionService.ingest(IotTelemetryKind.HOURLY, rawPayload).toResponseEntity();
    }

    /** Nhận heartbeat để cập nhật lần liên lạc gần nhất của thiết bị. */
    @PostMapping({"/heartbeat", "/ping"})
    public ResponseEntity<String> receiveHeartbeat(
            @RequestHeader(value = "X-Device-Key", required = false) String deviceKey,
            @RequestBody(required = false) String rawPayload) {

        if (!ingestionService.isValidDeviceKey(deviceKey)) {
            LOGGER.warn("Từ chối Heartbeat IoT: X-Device-Key không hợp lệ");
            return unauthorized("Khóa thiết bị không hợp lệ");
        }
        // Heartbeat chỉ cập nhật lastPingAt/lastSeenAt, không lưu telemetry
        return ingestionService.ingest(IotTelemetryKind.HEARTBEAT, rawPayload).toResponseEntity();
    }

    /** Nhận sự cố khẩn cấp (quá tải, rò rỉ) và chuyển sang IoT Service để cảnh báo ngay. */
    @PostMapping("/emergency")
    public ResponseEntity<String> receiveEmergency(
            @RequestHeader(value = "X-Device-Key", required = false) String deviceKey,
            @RequestBody String rawPayload) {

        if (!ingestionService.isValidDeviceKey(deviceKey)) {
            return unauthorized("Khóa thiết bị không hợp lệ");
        }
        return ingestionService.ingest(IotTelemetryKind.EMERGENCY, rawPayload).toResponseEntity();
    }

    /** Nhận tín hiệu chỉ số đã an toàn trở lại để tự đóng sự cố của phòng. */
    @PostMapping("/recovery")
    public ResponseEntity<String> receiveRecovery(
            @RequestHeader(value = "X-Device-Key", required = false) String deviceKey,
            @RequestBody String rawPayload) {

        if (!ingestionService.isValidDeviceKey(deviceKey)) {
            return unauthorized("Khóa thiết bị không hợp lệ");
        }
        return ingestionService.ingest(IotTelemetryKind.RECOVERY, rawPayload).toResponseEntity();
    }

    /** Phản hồi 401 khi thiếu hoặc sai khóa thiết bị. */
    private ResponseEntity<String> unauthorized(String message) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"" + message + "\"}");
    }
}
