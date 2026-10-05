package fit.se.smartdormitorymanagementsystemserver.service;

import java.util.Map;
import java.util.List;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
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

    /**
     * Bắt đầu train lại ở nền; AI tự áp dụng model mới nếu đạt cổng chất lượng. {@code feedback} là
     * các khung giờ nhân viên đã kết luận báo nhầm / sự cố thật để model học lại.
     */
    public JsonNode retrain(String requestedBy, List<Map<String, Object>> feedback) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("requestedBy", requestedBy);
        payload.set("feedback", objectMapper.valueToTree(feedback));
        return post("/anomaly/models/retrain", payload);
    }

    /** Báo cáo độ tin cậy chi tiết (precision, recall, F1, đường P-R, ...) của model đang chạy. */
    public JsonNode getEvaluation() {
        return post("/anomaly/models/evaluation", objectMapper.createObjectNode());
    }

    /** Lịch sử các lượt train (mới nhất trước), không kèm báo cáo đánh giá đầy đủ. */
    public JsonNode listJobs(int limit) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("limit", Math.max(1, Math.min(limit, 200)));
        return post("/anomaly/models/jobs", payload);
    }

    /** Hồ sơ đầy đủ của một lượt train, kèm báo cáo đánh giá. */
    public JsonNode getJob(String id) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("id", id);
        return post("/anomaly/models/jobs/details", payload);
    }

    /** Cách model chấm điểm, train, test và cổng chất lượng (lấy từ hằng số trong code AI). */
    public JsonNode getMethodology() {
        return post("/anomaly/models/methodology", objectMapper.createObjectNode());
    }

    /** Các tập test dùng để đo độ tin cậy: tóm tắt và danh sách phòng của từng tập. */
    public JsonNode getTestSets() {
        return post("/anomaly/models/test-sets", objectMapper.createObjectNode());
    }

    /** Các giờ của một phòng trong tập test, kèm điểm model đang chạy chấm cho từng giờ. */
    public JsonNode getTestSeries(String set, String room) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("set", set);
        payload.put("room", room);
        return post("/anomaly/models/test-sets/series", payload);
    }

    /** Nội dung file tập test (gzip, mỗi dòng một phòng). */
    public byte[] downloadTestSet(String set) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("set", set);
        return postRaw("/anomaly/models/test-sets/download", payload);
    }

    private JsonNode post(String path, ObjectNode payload) {
        byte[] body = postRaw(path, payload);
        try {
            return objectMapper.readTree(new String(body, StandardCharsets.UTF_8));
        } catch (RuntimeException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Dịch vụ AI trả về dữ liệu không hợp lệ");
        }
    }

    private byte[] postRaw(String path, ObjectNode payload) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString()));
        if (!serviceToken.isBlank()) request.header("X-Service-Token", serviceToken);
        try {
            HttpResponse<byte[]> response =
                    httpClient.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return response.body();
            }
            String message = errorMessage(new String(response.body(), StandardCharsets.UTF_8));
            if (status == 404) throw new ApiException(HttpStatus.NOT_FOUND, message);
            if (status == 409) throw new ApiException(HttpStatus.CONFLICT, message);
            if (status == 503) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, message);
            throw new ApiException(HttpStatus.BAD_GATEWAY, message);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Yêu cầu tới dịch vụ AI bị gián đoạn");
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Không kết nối được dịch vụ AI");
        }
    }

    private String errorMessage(String responseBody) {
        try {
            JsonNode body = objectMapper.readTree(responseBody);
            String message = body.path("message").asText();
            if (message.isBlank()) message = body.path("detail").path("message").asText();
            if (!message.isBlank()) return message;
        } catch (Exception ignored) {
        }
        return "Dịch vụ AI chưa thể xử lý yêu cầu";
    }
}
