package fit.se.smartdormitorymanagementsystemserver.controller;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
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

    public ServerIotTelemetryController(
            @Value("${app.iot.base-url}") String iotBaseUrl,
            @Value("${app.iot.device-key}") String expectedDeviceKey) {
        this.iotBaseUrl = iotBaseUrl.replaceAll("/+$", "");
        this.expectedDeviceKey = expectedDeviceKey;
    }

    @PostMapping({"/hourly", "/readings"})
    public ResponseEntity<String> receiveAndForwardHourlyTelemetry(
            @RequestHeader(value = "X-Device-Key", required = false) String deviceKey,
            @RequestBody String rawPayload) {

        // 1. Kiểm tra xác thực Device API Key bí mật
        if (deviceKey == null || !deviceKey.equals(expectedDeviceKey)) {
            LOGGER.warn("Từ chối gói tin IoT: X-Device-Key không hợp lệ hoặc thiếu header.");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Khóa thiết bị X-Device-Key không hợp lệ hoặc bị thiếu\"}");
        }

        // 2. Chuyển tiếp (Forward) sang IoT microservice (cổng 8081)
        String targetUrl = iotBaseUrl + "/api/sdms/v1/iot/telemetry/hourly";
        HttpRequest request = HttpRequest.newBuilder(URI.create(targetUrl))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .header("X-Device-Key", expectedDeviceKey)
                .POST(HttpRequest.BodyPublishers.ofString(rawPayload))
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
