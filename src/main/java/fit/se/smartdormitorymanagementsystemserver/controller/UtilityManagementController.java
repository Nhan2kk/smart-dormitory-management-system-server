package fit.se.smartdormitorymanagementsystemserver.controller;

import tools.jackson.databind.ObjectMapper;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/utilities")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('iot.xem')")
public class UtilityManagementController {
    private static final Logger LOGGER = LoggerFactory.getLogger(UtilityManagementController.class);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(6))
            .build();

    private final String iotBaseUrl;
    private final String expectedDeviceKey;
    private final RoomRepository roomRepository;
    private final ObjectMapper objectMapper;

    public UtilityManagementController(
            @Value("${app.iot.base-url}") String iotBaseUrl,
            @Value("${app.iot.device-key}") String expectedDeviceKey,
            RoomRepository roomRepository,
            ObjectMapper objectMapper) {
        this.iotBaseUrl = iotBaseUrl.replaceAll("/+$", "");
        this.expectedDeviceKey = expectedDeviceKey;
        this.roomRepository = roomRepository;
        this.objectMapper = objectMapper;
    }

    @PostMapping({"/summary", ""})
    public ResponseEntity<String> getSummary(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(required = false) String building,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year) {
        String targetUrl = iotBaseUrl + "/api/sdms/v1/iot/telemetry/summary";
        Map<String, Object> payload = buildFilterPayload(body, building, month, year, null, null);
        return forwardPostRequest(targetUrl, payload);
    }

    @PostMapping("/analytics")
    public ResponseEntity<String> getAnalytics(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(required = false) String building,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year) {
        String targetUrl = iotBaseUrl + "/api/sdms/v1/iot/telemetry/analytics";
        Map<String, Object> payload = buildFilterPayload(body, building, month, year, null, null);
        return forwardPostRequest(targetUrl, payload);
    }

    @PostMapping({"/rooms", "/rooms/list"})
    public ResponseEntity<String> getRooms(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(required = false) String building,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        String targetUrl = iotBaseUrl + "/api/sdms/v1/iot/telemetry/rooms";
        Map<String, Object> payload = buildFilterPayload(body, building, month, year, status, keyword);
        return forwardPostRequest(targetUrl, payload);
    }

    @PostMapping({"/rooms/{roomCode}/details", "/rooms/details"})
    public ResponseEntity<String> getRoomDetails(
            @PathVariable(required = false) String roomCode,
            @RequestBody(required = false) Map<String, Object> body) {
        String targetRoom = roomCode != null ? roomCode : (body != null && body.get("roomCode") != null ? String.valueOf(body.get("roomCode")) : null);
        if (targetRoom == null || targetRoom.isBlank()) {
            return ResponseEntity.badRequest().body("{\"message\":\"roomCode is required\"}");
        }
        String targetUrl = iotBaseUrl + "/api/sdms/v1/iot/telemetry/rooms/details";
        Map<String, Object> payload = Map.of("roomCode", targetRoom);
        return forwardPostRequest(targetUrl, payload);
    }

    @PostMapping("/bills/generate")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('iot.quan_ly') or hasAuthority('hoa_don.quan_ly')")
    public ResponseEntity<Map<String, Object>> generateUtilityBills(
            @RequestBody(required = false) Map<String, Object> payload) {
        String month = payload != null ? String.valueOf(payload.getOrDefault("month", "9")) : "9";
        String building = payload != null ? String.valueOf(payload.getOrDefault("building", "all")) : "all";

        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).body(Map.of(
                "status", "UNAVAILABLE",
                "message", "Chức năng lập hóa đơn điện nước chưa được kết nối với dữ liệu thực."
        ));
    }

    @PostMapping("/simulate/seed")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('iot.quan_ly')")
    public ResponseEntity<String> seedSimulatedTelemetry(
            @RequestBody(required = false) Map<String, Object> body) {
        String targetUrl = iotBaseUrl + "/api/sdms/v1/iot/telemetry/simulate/seed";
        return forwardPostRequest(targetUrl, body != null ? body : Map.of());
    }

    private Map<String, Object> buildFilterPayload(
            Map<String, Object> body, String building, Integer month, Integer year, String status, String keyword) {
        Map<String, Object> payload = new java.util.HashMap<>();
        if (body != null) {
            payload.putAll(body);
        }
        if (building != null && !payload.containsKey("building")) payload.put("building", building);
        if (month != null && !payload.containsKey("month")) payload.put("month", month);
        if (year != null && !payload.containsKey("year")) payload.put("year", year);
        if (status != null && !payload.containsKey("status")) payload.put("status", status);
        if (keyword != null && !payload.containsKey("keyword")) payload.put("keyword", keyword);
        return payload;
    }

    private ResponseEntity<String> forwardPostRequest(String url, Map<String, Object> payload) {
        try {
            String jsonBody = objectMapper.writeValueAsString(payload != null ? payload : Map.of());
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(6))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .header("X-Device-Key", expectedDeviceKey)
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300 && response.body() != null && !response.body().isBlank()) {
                return ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(response.body());
            }
            LOGGER.warn("IoT Service returned HTTP {} at {}", response.statusCode(), url);
        } catch (Exception ex) {
            LOGGER.warn("IoT Service query failed at {}: {}", url, ex.getMessage());
        }

        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"message\":\"IoT telemetry service unavailable\"}");
    }

}
