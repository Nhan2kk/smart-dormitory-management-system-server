package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.time.YearMonth;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.math.BigDecimal;
import java.util.Map;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class StudentUtilitiesService {
    private final CurrentUserService currentUserService;
    private final ResidencyRecordService residencyRecordService;
    private final UtilityTelemetryClient telemetryClient;
    private final UtilityPricingService pricing;
    private final ObjectMapper mapper;

    public StudentUtilitiesService(
            CurrentUserService currentUserService,
            ResidencyRecordService residencyRecordService,
            UtilityTelemetryClient telemetryClient,
            UtilityPricingService pricing,
            ObjectMapper mapper) {
        this.currentUserService = currentUserService;
        this.residencyRecordService = residencyRecordService;
        this.telemetryClient = telemetryClient;
        this.pricing = pricing;
        this.mapper = mapper;
    }

    public String getMyUtilities(String month) {
        if (month == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thiếu tháng cần xem");
        }
        YearMonth selectedMonth;
        try {
            selectedMonth = YearMonth.parse(month);
        } catch (DateTimeParseException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tháng phải có dạng YYYY-MM");
        }
        if (selectedMonth.getYear() < 2000 || selectedMonth.getYear() > 2100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Năm không hợp lệ");
        }

        String studentId = currentUserService.getCurrentStudent().getId();
        String roomCode = residencyRecordService.getCurrentOrThrow(studentId).roomCode();
        if (roomCode == null || roomCode.isBlank()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Sinh viên chưa có phòng hiện tại");
        }

        String raw = telemetryClient.post("rooms/monthly-usage", Map.of(
                "roomCode", roomCode,
                "month", selectedMonth.getMonthValue(),
                "year", selectedMonth.getYear()));
        JsonNode parsed = mapper.readTree(raw);
        if (!(parsed instanceof ObjectNode result)) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Dữ liệu IoT không hợp lệ");
        // The existing residency lookup identifies the current room only. Avoid attaching a past
        // month's room estimate to a student who may have moved since that month.
        boolean historical = selectedMonth.isBefore(YearMonth.from(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))));
        addEstimate(result, "electricity", "ELECTRICITY", "electricityEstimatedCost", selectedMonth, historical);
        addEstimate(result, "water", "WATER", "waterEstimatedCost", selectedMonth, historical);
        result.remove("electricityUnitPrice");
        result.remove("waterUnitPrice");
        result.put("calculationBasis", "ROOM_ESTIMATE");
        return mapper.writeValueAsString(result);
    }

    private void addEstimate(ObjectNode result, String readingsKey, String commodity, String outputKey,
                             YearMonth month, boolean historical) {
        BigDecimal quantity = BigDecimal.ZERO;
        boolean hasReading = false;
        JsonNode readings = result.get(readingsKey);
        if (readings != null && readings.isArray()) {
            String metric = "ELECTRICITY".equals(commodity) ? "consumptionKwh" : "consumptionM3";
            for (JsonNode row : readings) {
                JsonNode metrics = row.get("metrics");
                JsonNode value = metrics == null ? null : metrics.get(metric);
                if (value != null && value.isNumber() && value.decimalValue().signum() >= 0) {
                    quantity = quantity.add(value.decimalValue());
                    hasReading = true;
                }
            }
        }
        result.put(readingsKey + "Consumption", quantity);
        var tariff = pricing.tariffForMonth(commodity, month);
        var calculation = pricing.calculate(tariff, hasReading ? quantity : null);
        if (historical || calculation.estimatedCost() == null) result.putNull(outputKey);
        else result.put(outputKey, calculation.estimatedCost());
        result.put(readingsKey + "PriceStatus", historical ? "HISTORICAL_ROOM_UNVERIFIED" : calculation.priceStatus());
        if (tariff != null) result.put(readingsKey + "TariffVersionId", tariff.getId());
    }
}
