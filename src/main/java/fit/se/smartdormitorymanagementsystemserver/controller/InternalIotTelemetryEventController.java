package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotTelemetryUpdatedRequest;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.service.IotRealtimePublisher;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** IoT báo có số đo giờ mới để server đẩy WebSocket cho web và mobile. */
@RestController
@RequestMapping("/internal/iot/telemetry")
public class InternalIotTelemetryEventController {
    private final IotRealtimePublisher publisher;
    private final String serviceToken;

    /** Tạo controller dùng bộ phát realtime và service token nội bộ. */
    public InternalIotTelemetryEventController(
            IotRealtimePublisher publisher, @Value("${app.iot.service-token:}") String serviceToken) {
        this.publisher = publisher;
        this.serviceToken = serviceToken;
    }

    /**
     * IoT Service báo các phòng vừa có số đo giờ mới; Backend đẩy WebSocket để web/mobile tải lại. Sai token trả 401.
     */
    @PostMapping("/updated")
    public ResponseEntity<Void> telemetryUpdated(
            @RequestHeader(value = "X-Service-Token", required = false) String incomingToken,
            @Valid @RequestBody IotTelemetryUpdatedRequest request) {
        if (serviceToken == null || serviceToken.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Chưa cấu hình IOT_SERVICE_TOKEN cho kênh nội bộ");
        }
        if (incomingToken == null || !MessageDigest.isEqual(
                serviceToken.getBytes(StandardCharsets.UTF_8),
                incomingToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "X-Service-Token không hợp lệ hoặc bị thiếu");
        }
        publisher.publishTelemetryUpdates(request.rooms());
        return ResponseEntity.accepted().build();
    }
}
