package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffVersion;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.UtilityTariffService;
import fit.se.smartdormitorymanagementsystemserver.service.UtilityTelemetryClient;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** API điện nước toàn KTX cho ban quản lý: lấy số đo từ IoT Service và tính tiền theo biểu giá. */
@RestController
@RequestMapping("/management/utilities")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('iot.xem')")
public class UtilityManagementController {
    private static final String PRICE_CONFIGURED = "CONFIGURED";
    private static final String MISSING_READINGS = "MISSING_READINGS";
    private final UtilityTelemetryClient telemetryClient;
    private final UtilityTariffService pricing;
    private final ObjectMapper mapper;

    /** Tạo controller dùng client IoT, service biểu giá và JSON mapper. */
    public UtilityManagementController(UtilityTelemetryClient telemetryClient, UtilityTariffService pricing, ObjectMapper mapper) {
        this.telemetryClient = telemetryClient;
        this.pricing = pricing;
        this.mapper = mapper;
    }

    /** Tổng điện nước, số phòng, số bất thường kèm trạng thái giá (đủ số đo/chưa có giá). */
    @PostMapping({"/summary", ""})
    public ResponseEntity<String> getSummary(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(required = false) String building,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year) {
        Map<String, Object> payload = buildFilterPayload(body, building, month, year, null, null);
        ObjectNode summary = readObject(telemetryClient.post("summary", payload));
        ArrayNode rooms = pricedRooms(payload);
        BigDecimal total = BigDecimal.ZERO;
        String status = tariffStatus(payload);
        boolean complete = PRICE_CONFIGURED.equals(status);
        for (JsonNode room : rooms) {
            JsonNode cost = room.get("totalCost");
            if (cost == null || cost.isNull()) complete = false;
            else total = total.add(cost.decimalValue());
        }
        if (complete) summary.put("totalCost", total);
        else summary.putNull("totalCost");
        // Thiếu giá thì báo thiếu giá; đủ giá mà vẫn chưa ra tổng là do có phòng thiếu số đo.
        summary.put("priceStatus", complete ? PRICE_CONFIGURED : PRICE_CONFIGURED.equals(status) ? MISSING_READINGS : status);
        return json(summary);
    }

    /** Xu hướng theo tháng, theo tòa và top phòng dùng nhiều. */
    @ReadRateLimit(key = "utilityManagement.getAnalytics")
    @PostMapping("/analytics")
    public ResponseEntity<String> getAnalytics(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(required = false) String building,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year) {
        Map<String, Object> payload = buildFilterPayload(body, building, month, year, null, null);
        return forwardPostRequest("analytics", payload);
    }

    /** Điện nước từng phòng kèm tiền điện, tiền nước theo biểu giá, có sắp xếp. */
    @ReadRateLimit(key = "utilityManagement.getRooms")
    @PostMapping({"/rooms", "/rooms/list"})
    public ResponseEntity<String> getRooms(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(required = false) String building,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        Map<String, Object> payload = buildFilterPayload(body, building, month, year, status, keyword);
        return json(pricedRooms(payload));
    }

    /**
     * Danh sách phòng có phân trang + sắp xếp (page bắt đầu từ 0). Sắp xếp làm ở đây vì chi phí
     * điện nước chỉ được tính sau khi áp bảng giá; lọc keyword/status đã do dịch vụ IoT xử lý.
     */
    @ReadRateLimit(key = "utilityManagement.getRoomPage")
    @PostMapping("/rooms/page")
    public ResponseEntity<String> getRoomPage(@RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> payload = buildFilterPayload(body, null, null, null, null, null);
        int page = Math.max(0, number(payload.remove("page"), 0));
        int size = Math.min(100, Math.max(1, number(payload.remove("size"), 10)));
        Object sortBy = payload.remove("sortBy");
        boolean descending = "desc".equalsIgnoreCase(String.valueOf(payload.remove("sortDir")));

        List<JsonNode> rooms = new ArrayList<>();
        pricedRooms(payload).forEach(rooms::add);
        Comparator<JsonNode> comparator = roomComparator(sortBy == null ? null : sortBy.toString(), descending);
        if (comparator != null) rooms.sort(comparator);

        int totalPages = (int) Math.ceil(rooms.size() / (double) size);
        int from = Math.min(page * size, rooms.size());
        ArrayNode content = mapper.createArrayNode();
        rooms.subList(from, Math.min(from + size, rooms.size())).forEach(content::add);

        ObjectNode result = mapper.createObjectNode();
        result.set("content", content);
        result.put("page", page);
        result.put("size", size);
        result.put("totalElements", rooms.size());
        result.put("totalPages", totalPages);
        result.put("first", page == 0);
        result.put("last", page >= totalPages - 1);
        return json(result);
    }

    /** Cột được phép sắp xếp → khóa so sánh; giá trị rỗng (chưa cấu hình giá) luôn xếp cuối. */
    private Comparator<JsonNode> roomComparator(String sortBy, boolean descending) {
        if (sortBy == null || sortBy.isBlank()) return null;
        Comparator<JsonNode> base = switch (sortBy) {
            case "room" -> Comparator.comparing(room -> room.path("roomCode").asText(""), String.CASE_INSENSITIVE_ORDER);
            case "building" -> Comparator.comparing((JsonNode room) -> room.path("buildingCode").asText(""), String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(room -> room.path("roomCode").asText(""), String.CASE_INSENSITIVE_ORDER);
            case "occupants" -> Comparator.comparingInt(room -> room.path("occupantsCount").asInt(0));
            case "electricity" -> Comparator.comparingDouble(room -> room.path("electricityKwh").asDouble(0));
            case "water" -> Comparator.comparingDouble(room -> room.path("waterM3").asDouble(0));
            case "electricityCost" -> nullableDecimal("electricityCost", descending);
            case "waterCost" -> nullableDecimal("waterCost", descending);
            case "total" -> nullableDecimal("totalCost", descending);
            case "status" -> Comparator.comparingInt(room -> room.path("hasAnomaly").asBoolean(false) ? 1 : 0);
            default -> null;
        };
        if (base == null) return null;
        // Cột chi phí đã tự xử lý chiều (để giá trị rỗng vẫn nằm cuối khi đảo chiều).
        boolean handlesDirection = sortBy.endsWith("Cost") || sortBy.equals("total");
        return descending && !handlesDirection ? base.reversed() : base;
    }

    /** So sánh theo một trường số, phòng thiếu giá trị luôn xếp cuối. */
    private Comparator<JsonNode> nullableDecimal(String field, boolean descending) {
        Comparator<BigDecimal> order = descending ? Comparator.reverseOrder() : Comparator.naturalOrder();
        return Comparator.comparing(
                room -> room.get(field) == null || room.get(field).isNull() ? null : room.get(field).decimalValue(),
                Comparator.nullsLast(order));
    }

    /** Số đo hiện tại và 24 giờ gần nhất của một phòng; thiếu mã phòng trả 400. */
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

    /** Tạo hóa đơn điện nước theo tháng và tòa (chức năng cũ, giữ để tương thích). */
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

    /** Gộp bộ lọc từ body và tham số (tòa, tháng, năm, trạng thái, từ khóa) để gửi IoT Service. */
    private Map<String, Object> buildFilterPayload(
            Map<String, Object> body, String building, Integer month, Integer year, String status, String keyword) {
        Map<String, Object> payload = new HashMap<>();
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

    /** Gọi IoT Service và trả nguyên JSON. */
    private ResponseEntity<String> forwardPostRequest(String endpoint, Map<String, Object> payload) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(telemetryClient.post(endpoint, payload));
    }

    /** Danh sách phòng từ IoT Service được tính thêm tiền điện, tiền nước. */
    private ArrayNode pricedRooms(Map<String, Object> payload) {
        JsonNode parsed = read(telemetryClient.post("rooms", payload));
        if (!(parsed instanceof ArrayNode rooms)) throw new IllegalStateException("IoT rooms response is not an array");
        int month = number(payload.get("month"), LocalDate.now().getMonthValue());
        int year = number(payload.get("year"), LocalDate.now().getYear());
        YearMonth period = YearMonth.of(year, month);
        UtilityTariffVersion electricity = pricing.tariffForMonth("ELECTRICITY", period);
        UtilityTariffVersion water = pricing.tariffForMonth("WATER", period);
        for (JsonNode node : rooms) {
            if (!(node instanceof ObjectNode room)) continue;
            var electricCost = pricing.calculate(electricity, room.path("hasElectricityData").asBoolean(false) ? decimal(room.get("electricityKwh")) : null);
            var waterCost = pricing.calculate(water, room.path("hasWaterData").asBoolean(false) ? decimal(room.get("waterM3")) : null);
            if (electricCost.estimatedCost() == null) room.putNull("electricityCost");
            else room.put("electricityCost", electricCost.estimatedCost());
            if (waterCost.estimatedCost() == null) room.putNull("waterCost");
            else room.put("waterCost", waterCost.estimatedCost());
            if (electricCost.estimatedCost() == null || waterCost.estimatedCost() == null) room.putNull("totalCost");
            else room.put("totalCost", electricCost.estimatedCost().add(waterCost.estimatedCost()));
            room.put("priceStatus", priceStatus(electricity, water, electricCost.estimatedCost() != null && waterCost.estimatedCost() != null));
            if (electricity != null) room.put("electricityTariffVersionId", electricity.getId());
            if (water != null) room.put("waterTariffVersionId", water.getId());
        }
        return rooms;
    }
    /** Trạng thái giá của cả tháng (chưa xét số đo). */
    private String tariffStatus(Map<String, Object> payload) {
        int month = number(payload.get("month"), LocalDate.now().getMonthValue());
        int year = number(payload.get("year"), LocalDate.now().getYear());
        YearMonth period = YearMonth.of(year, month);
        return priceStatus(pricing.tariffForMonth("ELECTRICITY", period), pricing.tariffForMonth("WATER", period), true);
    }

    /**
     * Mã lý do chi phí ước tính: thiếu giá điện/nước của tháng (giá tháng = giá có hiệu lực ngày 01),
     * thiếu số đo, hoặc đã đủ để tính. Frontend dịch mã này thành câu hiển thị.
     */
    private static String priceStatus(UtilityTariffVersion electricity, UtilityTariffVersion water, boolean hasCost) {
        if (electricity == null && water == null) return "MISSING_TARIFF";
        if (electricity == null) return "MISSING_ELECTRICITY_TARIFF";
        if (water == null) return "MISSING_WATER_TARIFF";
        return hasCost ? PRICE_CONFIGURED : MISSING_READINGS;
    }
    /** Số nguyên từ giá trị bất kỳ; sai định dạng thì dùng giá trị mặc định. */
    private int number(Object value, int fallback) {
        if (value == null) return fallback;
        try { return Integer.parseInt(value.toString()); } catch (NumberFormatException exception) { return fallback; }
    }
    /** Số thập phân từ JSON; {@code null} nếu thiếu. */
    private BigDecimal decimal(JsonNode node) {
        return node == null || node.isNull() ? null : node.decimalValue();
    }

    /** Đọc chuỗi JSON. */
    private JsonNode read(String raw) {
        return mapper.readTree(raw);
    }

    /** Đọc chuỗi JSON phải là object. */
    private ObjectNode readObject(String raw) {
        JsonNode parsed = read(raw);
        if (!(parsed instanceof ObjectNode object)) throw new IllegalStateException("IoT summary response is not an object");
        return object;
    }
    /** Trả một nút JSON với content type application/json. */
    private ResponseEntity<String> json(JsonNode node) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(mapper.writeValueAsString(node));
    }

}
