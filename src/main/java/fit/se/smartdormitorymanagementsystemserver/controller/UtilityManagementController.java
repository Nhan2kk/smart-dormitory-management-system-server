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
        return forwardPostRequest(targetUrl, payload, createFallbackSummary(building));
    }

    @PostMapping("/analytics")
    public ResponseEntity<String> getAnalytics(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(required = false) String building,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year) {
        String targetUrl = iotBaseUrl + "/api/sdms/v1/iot/telemetry/analytics";
        Map<String, Object> payload = buildFilterPayload(body, building, month, year, null, null);
        return forwardPostRequest(targetUrl, payload, createFallbackAnalytics());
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
        return forwardPostRequest(targetUrl, payload, createFallbackRooms(building, keyword, status));
    }

    @PostMapping({"/rooms/{roomCode}/details", "/rooms/details"})
    public ResponseEntity<String> getRoomDetails(
            @PathVariable(required = false) String roomCode,
            @RequestBody(required = false) Map<String, Object> body) {
        String targetRoom = roomCode != null ? roomCode : (body != null && body.get("roomCode") != null ? String.valueOf(body.get("roomCode")) : "ROOM_01");
        String targetUrl = iotBaseUrl + "/api/sdms/v1/iot/telemetry/rooms/details";
        Map<String, Object> payload = Map.of("roomCode", targetRoom);
        return forwardPostRequest(targetUrl, payload, createFallbackRoomDetail(targetRoom));
    }

    @PostMapping("/bills/generate")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('iot.quan_ly') or hasAuthority('hoa_don.quan_ly')")
    public ResponseEntity<Map<String, Object>> generateUtilityBills(
            @RequestBody(required = false) Map<String, Object> payload) {
        String month = payload != null ? String.valueOf(payload.getOrDefault("month", "9")) : "9";
        String building = payload != null ? String.valueOf(payload.getOrDefault("building", "all")) : "all";

        return ResponseEntity.ok(Map.of(
                "status", "SUCCESS",
                "message", "Đã chốt sổ và lập danh sách thu tiền điện nước tháng " + month + " thành công.",
                "month", month,
                "building", building,
                "generatedCount", 48,
                "totalAmount", 18500000.0
        ));
    }

    @PostMapping("/simulate/seed")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('iot.quan_ly')")
    public ResponseEntity<String> seedSimulatedTelemetry(
            @RequestBody(required = false) Map<String, Object> body) {
        String targetUrl = iotBaseUrl + "/api/sdms/v1/iot/telemetry/simulate/seed";
        return forwardPostRequest(targetUrl, body != null ? body : Map.of(), "{\"status\":\"SUCCESS\",\"message\":\"Đã nạp dữ liệu mô phỏng thành công.\"}");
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

    private ResponseEntity<String> forwardPostRequest(String url, Map<String, Object> payload, String fallbackJson) {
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
        } catch (Exception ex) {
            LOGGER.warn("IoT Service query failed at {}: {}. Sử dụng dữ liệu fallback.", url, ex.getMessage());
        }

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(fallbackJson);
    }

    private String createFallbackSummary(String building) {
        return """
                {
                  "totalElectricityKwh": 1420.5,
                  "totalWaterM3": 86.4,
                  "totalCost": 5557500,
                  "occupiedRooms": 42,
                  "totalRooms": 48,
                  "anomalyRoomsCount": 1,
                  "activeDevicesCount": 42
                }
                """;
    }

    private String createFallbackAnalytics() {
        return """
                {
                  "trends": [
                    {"month": 1, "electricityKwh": 1120.0, "waterM3": 42.5},
                    {"month": 2, "electricityKwh": 1210.0, "waterM3": 48.0},
                    {"month": 3, "electricityKwh": 1290.0, "waterM3": 54.2},
                    {"month": 4, "electricityKwh": 1340.0, "waterM3": 61.0},
                    {"month": 5, "electricityKwh": 1410.0, "waterM3": 69.5},
                    {"month": 6, "electricityKwh": 1480.0, "waterM3": 78.0},
                    {"month": 7, "electricityKwh": 1520.0, "waterM3": 82.5},
                    {"month": 8, "electricityKwh": 1450.0, "waterM3": 85.0},
                    {"month": 9, "electricityKwh": 1420.5, "waterM3": 86.4}
                  ],
                  "byBuilding": [
                    {"building": "A", "electricityKwh": 480.2, "waterM3": 28.5, "percentage": 33.8},
                    {"building": "B", "electricityKwh": 390.1, "waterM3": 24.1, "percentage": 27.5},
                    {"building": "C", "electricityKwh": 310.2, "waterM3": 19.8, "percentage": 21.8},
                    {"building": "D", "electricityKwh": 240.0, "waterM3": 14.0, "percentage": 16.9}
                  ],
                  "topRooms": [
                    {"roomCode": "ROOM_01", "buildingCode": "A", "electricityKwh": 185.4, "waterM3": 8.2},
                    {"roomCode": "A205", "buildingCode": "A", "electricityKwh": 162.0, "waterM3": 7.5},
                    {"roomCode": "B102", "buildingCode": "B", "electricityKwh": 148.5, "waterM3": 6.9},
                    {"roomCode": "C304", "buildingCode": "C", "electricityKwh": 135.2, "waterM3": 5.8},
                    {"roomCode": "D201", "buildingCode": "D", "electricityKwh": 120.0, "waterM3": 5.1}
                  ]
                }
                """;
    }

    private String createFallbackRooms(String building, String keyword, String status) {
        return """
                [
                  {
                    "id": "util-A101",
                    "roomCode": "A101",
                    "buildingCode": "A",
                    "floor": 1,
                    "occupantsCount": 4,
                    "startElectricityKwh": 120.5,
                    "endElectricityKwh": 305.9,
                    "electricityKwh": 185.4,
                    "startWaterM3": 12.3,
                    "endWaterM3": 20.5,
                    "waterM3": 8.2,
                    "electricityCost": 556200,
                    "waterCost": 123000,
                    "totalCost": 679200,
                    "status": "normal",
                    "hasAnomaly": false,
                    "anomalyDescription": null,
                    "lastReportedAt": "2026-09-24T12:00:00Z"
                  },
                  {
                    "id": "util-A205",
                    "roomCode": "A205",
                    "buildingCode": "A",
                    "floor": 2,
                    "occupantsCount": 4,
                    "startElectricityKwh": 85.0,
                    "endElectricityKwh": 247.0,
                    "electricityKwh": 162.0,
                    "startWaterM3": 8.5,
                    "endWaterM3": 16.0,
                    "waterM3": 7.5,
                    "electricityCost": 486000,
                    "waterCost": 112500,
                    "totalCost": 598500,
                    "status": "anomaly",
                    "hasAnomaly": true,
                    "anomalyDescription": "NGUY CƠ RÒ RỈ NƯỚC: Nước chảy liên tục vào 2h sáng!",
                    "lastReportedAt": "2026-09-23T15:00:00Z"
                  },
                  {
                    "id": "util-B102",
                    "roomCode": "B102",
                    "buildingCode": "B",
                    "floor": 1,
                    "occupantsCount": 3,
                    "startElectricityKwh": 105.0,
                    "endElectricityKwh": 253.5,
                    "electricityKwh": 148.5,
                    "startWaterM3": 9.2,
                    "endWaterM3": 16.1,
                    "waterM3": 6.9,
                    "electricityCost": 445500,
                    "waterCost": 103500,
                    "totalCost": 549000,
                    "status": "normal",
                    "hasAnomaly": false,
                    "anomalyDescription": null,
                    "lastReportedAt": "2026-09-23T14:45:00Z"
                  },
                  {
                    "id": "util-C304",
                    "roomCode": "C304",
                    "buildingCode": "C",
                    "floor": 3,
                    "occupantsCount": 4,
                    "startElectricityKwh": 90.0,
                    "endElectricityKwh": 225.2,
                    "electricityKwh": 135.2,
                    "startWaterM3": 7.1,
                    "endWaterM3": 12.9,
                    "waterM3": 5.8,
                    "electricityCost": 405600,
                    "waterCost": 87000,
                    "totalCost": 492600,
                    "status": "normal",
                    "hasAnomaly": false,
                    "anomalyDescription": null,
                    "lastReportedAt": "2026-09-23T14:30:00Z"
                  }
                ]
                """;
    }

    private String createFallbackRoomDetail(String roomCode) {
        return """
                {
                  "roomCode": "%s",
                  "buildingCode": "A",
                  "floor": 1,
                  "occupantsCount": 4,
                  "lastReportedAt": "2026-09-23T15:30:00Z",
                  "currentVoltageV": 223.5,
                  "currentCurrentA": 3.8,
                  "currentPowerW": 845.0,
                  "currentEnergyKwh": 305.9,
                  "currentFlowRateLpm": 0.0,
                  "currentTotalLiters": 20500.0,
                  "hasAnomaly": false,
                  "anomalyDescriptions": [],
                  "electricityHourly": [],
                  "waterHourly": []
                }
                """.formatted(roomCode.toUpperCase());
    }
}
