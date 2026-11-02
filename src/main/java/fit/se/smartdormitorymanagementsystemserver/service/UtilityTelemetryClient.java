package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/** Shared IoT telemetry client. User permissions remain enforced by the calling controllers. */
@Service
public class UtilityTelemetryClient {
    private static final Logger LOGGER = LoggerFactory.getLogger(UtilityTelemetryClient.class);
    private static final String TELEMETRY_PATH = "/api/sdms/v1/iot/telemetry/";

    private final HttpClient httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final String iotBaseUrl;
    private final String deviceKey;
    private final ObjectMapper objectMapper;

    /** Tạo client gọi API dữ liệu đo của IoT Service. */
    public UtilityTelemetryClient(
            @Value("${app.iot.base-url}") String iotBaseUrl,
            @Value("${app.iot.device-key}") String deviceKey,
            ObjectMapper objectMapper) {
        this.iotBaseUrl = iotBaseUrl.replaceAll("/+$", "");
        this.deviceKey = deviceKey;
        this.objectMapper = objectMapper;
    }

    /** Gửi POST tới API dữ liệu đo của IoT; trả nội dung JSON hoặc null khi lỗi. */
    public String post(String endpoint, Map<String, Object> payload) {
        String url = iotBaseUrl + TELEMETRY_PATH + endpoint;
        try {
            String json = objectMapper.writeValueAsString(payload);
            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json));
            if (deviceKey != null && !deviceKey.isBlank()) {
                reqBuilder.header("X-Device-Key", deviceKey);
            }
            HttpRequest request = reqBuilder.build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300
                    && response.body() != null && !response.body().isBlank()) {
                return response.body();
            }
            LOGGER.warn("IoT telemetry returned HTTP {} at {}. Body: {}", response.statusCode(), url, response.body());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            LOGGER.warn("IoT telemetry request interrupted at {}", url);
        } catch (Exception exception) {
            LOGGER.warn("IoT telemetry query failed at {}: {}", url, exception.getMessage());
        }
        throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Chưa thể lấy dữ liệu từ IoT service");
    }
}
