package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.AiAnomalyModelClient;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.IotIncidentService;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** Xem và train lại model AI phát hiện bất thường điện/nước. */
@RestController
@RequestMapping("/management/ai/anomaly-models")
@RequiredArgsConstructor
public class AiAnomalyModelController {

    private static final Pattern TEST_SET_NAME = Pattern.compile("^[A-Za-z0-9_]{1,100}$");

    private final AiAnomalyModelClient aiAnomalyModelClient;
    private final IotIncidentService iotIncidentService;
    private final CurrentUserService currentUserService;
    private final AuditLogService auditLogService;

    /** Trạng thái mô hình AI phát hiện bất thường đang dùng (phiên bản, thời điểm huấn luyện). */
    @PostMapping("/status")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('model_ai.xem')")
    public ResponseEntity<JsonNode> getStatus() {
        return ResponseEntity.ok(aiAnomalyModelClient.getStatus());
    }

    /** Kết quả đánh giá độ chính xác của mô hình hiện tại. */
    @PostMapping("/evaluation")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('model_ai.xem')")
    public ResponseEntity<JsonNode> getEvaluation() {
        return ResponseEntity.ok(aiAnomalyModelClient.getEvaluation());
    }

    /** Đánh giá lại model đang chạy (không train) để có báo cáo và biểu đồ mới, ghi nhận người chạy. */
    @PostMapping("/evaluation/refresh")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('model_ai.huan_luyen')")
    public ResponseEntity<JsonNode> refreshEvaluation() {
        User actor = currentUserService.requireCurrentUser();
        JsonNode job = aiAnomalyModelClient.refreshEvaluation(actor.getUsername());
        auditLogService.recordSuccess(
                AuditLogService.AI_MODEL_CATEGORY,
                "REEVALUATE_ANOMALY_MODEL",
                "Yêu cầu đánh giá lại model AI phát hiện bất thường điện nước",
                "AI_ANOMALY_MODEL",
                job.path("modelVersion").asText(),
                job.path("modelVersion").asText(),
                null,
                null,
                actor,
                Map.of("modelVersion", job.path("modelVersion").asText()));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(job);
    }

    /** Danh sách lượt huấn luyện lại gần nhất (mặc định 50, theo {@code limit}). */
    @ReadRateLimit(key = "aiAnomalyModel.listJobs")
    @PostMapping("/jobs")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('model_ai.xem')")
    public ResponseEntity<JsonNode> listJobs(@RequestBody(required = false) JsonNode request) {
        int limit = request != null && request.has("limit") ? request.path("limit").asInt(50) : 50;
        return ResponseEntity.ok(aiAnomalyModelClient.listJobs(limit));
    }

    /** Chi tiết một lượt huấn luyện theo {@code id}; id rỗng hoặc dài quá 100 ký tự bị từ chối. */
    @PostMapping("/jobs/details")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('model_ai.xem')")
    public ResponseEntity<JsonNode> getJob(@RequestBody JsonNode request) {
        String id = request == null ? "" : request.path("id").asText("").trim();
        if (id.isEmpty() || id.length() > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thiếu mã lượt train");
        }
        return ResponseEntity.ok(aiAnomalyModelClient.getJob(id));
    }

    /** Cách model chấm điểm, train, test và cổng chất lượng. */
    @PostMapping("/methodology")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('model_ai.xem')")
    public ResponseEntity<JsonNode> getMethodology() {
        return ResponseEntity.ok(aiAnomalyModelClient.getMethodology());
    }

    /** Các tập test dùng để đo độ tin cậy của model. */
    @ReadRateLimit(key = "aiAnomalyModel.getTestSets")
    @PostMapping("/test-sets")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('model_ai.xem')")
    public ResponseEntity<JsonNode> getTestSets() {
        return ResponseEntity.ok(aiAnomalyModelClient.getTestSets());
    }

    /** Các giờ của một phòng trong tập test, kèm điểm model đang chạy chấm. */
    @ReadRateLimit(key = "aiAnomalyModel.getTestSeries")
    @PostMapping("/test-sets/series")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('model_ai.xem')")
    public ResponseEntity<JsonNode> getTestSeries(@RequestBody JsonNode request) {
        String set = testSetName(request);
        String room = request.path("room").asText("").trim();
        if (room.isEmpty() || room.length() > 50) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thiếu mã phòng của tập test");
        }
        return ResponseEntity.ok(aiAnomalyModelClient.getTestSeries(set, room));
    }

    /** Tải file tập test (gzip, mỗi dòng một phòng). */
    @PostMapping("/test-sets/download")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('model_ai.xem')")
    public ResponseEntity<byte[]> downloadTestSet(@RequestBody JsonNode request) {
        String set = testSetName(request);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/gzip"))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(set + ".jsonl.gz").build().toString())
                .body(aiAnomalyModelClient.downloadTestSet(set));
    }

    /** Tên bộ dữ liệu kiểm thử trong request, chỉ chấp nhận tên đúng định dạng cho phép. */
    private static String testSetName(JsonNode request) {
        String set = request == null ? "" : request.path("set").asText("").trim();
        if (!TEST_SET_NAME.matcher(set).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tên tập test không hợp lệ");
        }
        return set;
    }

    /** Độ chính xác thực tế từ kết luận của nhân viên khi đóng sự cố. */
    @PostMapping("/real-accuracy")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('model_ai.xem')")
    public ResponseEntity<Map<String, Object>> getRealAccuracy() {
        return ResponseEntity.ok(iotIncidentService.realAccuracy());
    }

    /** Yêu cầu AI service huấn luyện lại mô hình, ghi nhận người thực hiện. */
    @PostMapping("/retrain")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('model_ai.huan_luyen')")
    public ResponseEntity<JsonNode> retrain() {
        User actor = currentUserService.requireCurrentUser();
        JsonNode job = aiAnomalyModelClient.retrain(
                actor.getUsername(), iotIncidentService.verdictFeedback());
        auditLogService.recordSuccess(
                AuditLogService.AI_MODEL_CATEGORY,
                "RETRAIN_ANOMALY_MODEL",
                "Yêu cầu train lại model AI phát hiện bất thường điện nước",
                "AI_ANOMALY_MODEL",
                job.path("id").asText(),
                job.path("previousVersion").asText(),
                null,
                null,
                actor,
                Map.of("previousVersion", job.path("previousVersion").asText()));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(job);
    }
}
