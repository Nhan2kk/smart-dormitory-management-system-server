package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.service.UtilityTelemetryClient;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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
    private final UtilityTelemetryClient telemetryClient;

    public UtilityManagementController(UtilityTelemetryClient telemetryClient) {
        this.telemetryClient = telemetryClient;
    }

    @PostMapping({"/summary", ""})
    public ResponseEntity<String> getSummary(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(required = false) String building,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year) {
        Map<String, Object> payload = buildFilterPayload(body, building, month, year, null, null);
        return forwardPostRequest("summary", payload);
    }

    @PostMapping("/analytics")
    public ResponseEntity<String> getAnalytics(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(required = false) String building,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year) {
        Map<String, Object> payload = buildFilterPayload(body, building, month, year, null, null);
        return forwardPostRequest("analytics", payload);
    }

    @PostMapping({"/rooms", "/rooms/list"})
    public ResponseEntity<String> getRooms(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(required = false) String building,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        Map<String, Object> payload = buildFilterPayload(body, building, month, year, status, keyword);
        return forwardPostRequest("rooms", payload);
    }

    @PostMapping({"/rooms/{roomCode}/details", "/rooms/details"})
    public ResponseEntity<String> getRoomDetails(
            @PathVariable(required = false) String roomCode,
            @RequestBody(required = false) Map<String, Object> body) {
        String targetRoom = roomCode != null ? roomCode : (body != null && body.get("roomCode") != null ? String.valueOf(body.get("roomCode")) : null);
        if (targetRoom == null || targetRoom.isBlank()) {
            return ResponseEntity.badRequest().body("{\"message\":\"roomCode is required\"}");
        }
        Map<String, Object> payload = Map.of("roomCode", targetRoom);
        return forwardPostRequest("rooms/details", payload);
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
        return forwardPostRequest("simulate/seed", body != null ? body : Map.of());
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

    private ResponseEntity<String> forwardPostRequest(String endpoint, Map<String, Object> payload) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(telemetryClient.post(endpoint, payload));
    }

}
