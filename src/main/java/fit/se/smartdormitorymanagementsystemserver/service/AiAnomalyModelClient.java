package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/** Gọi API quản lý model phát hiện bất thường điện/nước của AI service. */
@Service
public class AiAnomalyModelClient {
    private final HttpClient httpClient =
            HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String serviceToken;

    public AiAnomalyModelClient(
            ObjectMapper objectMapper,
            @Value("${app.ai.base-url}") String baseUrl,
            @Value("${app.ai.service-token:}") String serviceToken) {
        this.objectMapper = objectMapper;
        this.baseUrl = AiServiceApiUrlNormalizer.normalizeApiBaseUrl(baseUrl);
        this.serviceToken = serviceToken;
    }

    /** Model đang chạy, các phiên bản đã lưu và lần train lại gần nhất. */
    public JsonNode getStatus() {
        return post("/anomaly/models/status", objectMapper.createObjectNode());
    }

    /** Bắt đầu train lại ở nền; AI tự áp dụng model mới nếu đạt cổng chất lượng. */
    public JsonNode retrain(String requestedBy) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("requestedBy", requestedBy);
        return post("/anomaly/models/retrain", payload);
    }

    private JsonNode post(String path, ObjectNode payload) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString()));
        if (!serviceToken.isBlank()) request.header("X-Service-Token", serviceToken);
        try {
            HttpResponse<String> response =
                    httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status == 409) {
                throw new ApiException(HttpStatus.CONFLICT, errorMessage(response.body()));
            }
            if (status == 503) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, errorMessage(response.body()));
            }
            if (status < 200 || status >= 300) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, errorMessage(response.body()));
            }
            return objectMapper.readTree(response.body());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Yêu cầu tới dịch vụ AI bị gián đoạn");
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Không kết nối được dịch vụ AI");
        }
    }

    private String errorMessage(String responseBody) {
        try {
            String message = objectMapper.readTree(responseBody).path("message").asText();
            if (!message.isBlank()) return message;
        } catch (Exception ignored) {
        }
        return "Dịch vụ AI chưa thể xử lý yêu cầu";
    }
}
