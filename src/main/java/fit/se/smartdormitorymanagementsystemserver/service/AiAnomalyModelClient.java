package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/** Gọi API quản lý model phát hiện bất thường điện/nước của AI service. */
@Service
public class AiAnomalyModelClient {
    private static final Logger LOGGER = LoggerFactory.getLogger(AiAnomalyModelClient.class);
    private final HttpClient httpClient =
            HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String serviceToken;

    /** Tạo client gọi API mô hình phát hiện bất thường của AI service. */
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
        return post("/anomaly/models/retrain", payload, false);
    }

    /**
     * Đánh giá lại model đang chạy ở nền (không train) để tính lại báo cáo và dữ liệu biểu đồ; tiến độ
     * nằm ở {@code evaluationJob} của trạng thái model.
     */
    public JsonNode refreshEvaluation(String requestedBy) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("requestedBy", requestedBy);
        return post("/anomaly/models/evaluation/refresh", payload, false);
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

    /** Gọi API AI và đọc JSON (thử lại khi lỗi kết nối). */
    private JsonNode post(String path, ObjectNode payload) {
        return post(path, payload, true);
    }

    /** Gọi API AI và đọc JSON; lỗi đọc trả 502. */
    private JsonNode post(String path, ObjectNode payload, boolean retryOnConnectionError) {
        byte[] body = postRaw(path, payload, retryOnConnectionError);
        try {
            return objectMapper.readTree(new String(body, StandardCharsets.UTF_8));
        } catch (RuntimeException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Dịch vụ AI trả về dữ liệu không hợp lệ");
        }
    }

    /** Gọi API AI lấy nội dung thô (thử lại khi lỗi kết nối). */
    private byte[] postRaw(String path, ObjectNode payload) {
        return postRaw(path, payload, true);
    }

    /**
     * Gửi request tới AI. Kết nối keep-alive có thể vừa bị phía AI đóng đúng lúc được dùng lại
     * ("connection reset"); với request chỉ đọc thì gửi lại một lần trên kết nối mới. Không thử lại khi
     * hết thời gian chờ (AI đang bận, gửi lại chỉ làm chờ lâu gấp đôi).
     */
    private byte[] postRaw(String path, ObjectNode payload, boolean retryOnConnectionError) {
        try {
            return send(path, payload);
        } catch (IOException exception) {
            if (retryOnConnectionError && !(exception instanceof HttpTimeoutException)) {
                LOGGER.warn("AI request {} failed ({}), retrying once", path, exception.toString());
                try {
                    return send(path, payload);
                } catch (IOException retryException) {
                    throw connectionError(path, retryException);
                }
            }
            throw connectionError(path, exception);
        }
    }

    /** Lỗi 504 khi quá thời gian, 502 khi không kết nối được AI service. */
    private ApiException connectionError(String path, IOException exception) {
        LOGGER.warn("AI request {} failed: {}", path, exception.toString());
        return exception instanceof HttpTimeoutException
                ? new ApiException(HttpStatus.GATEWAY_TIMEOUT, "Dịch vụ AI đang bận, vui lòng thử lại sau")
                : new ApiException(HttpStatus.BAD_GATEWAY, "Không kết nối được dịch vụ AI");
    }

    /** Gửi request tới AI service (kèm service token); mã lỗi HTTP chuyển thành ApiException. */
    private byte[] send(String path, ObjectNode payload) throws IOException {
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
        }
    }

    /** Thông điệp lỗi trong phản hồi của AI service. */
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
