package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityDirectory;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Điện nước của phòng sinh viên đang ở theo tháng (lấy từ IoT Service, kèm ước tính tiền). */
@Service
public class StudentUtilitiesService {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    private final CurrentUserService currentUserService;
    private final ResidencyRecordService residencyRecordService;
    private final CheckInRecordRepository checkInRecordRepository;
    private final UtilityTelemetryClient telemetryClient;
    private final UtilityTariffService pricing;
    private final ObjectMapper mapper;
    private final RoomUtilityDirectory directory;

    /** Tạo dịch vụ điện nước cho sinh viên. */
    public StudentUtilitiesService(
            CurrentUserService currentUserService,
            ResidencyRecordService residencyRecordService,
            CheckInRecordRepository checkInRecordRepository,
            UtilityTelemetryClient telemetryClient,
            UtilityTariffService pricing,
            ObjectMapper mapper,
            RoomUtilityDirectory directory) {
        this.currentUserService = currentUserService;
        this.residencyRecordService = residencyRecordService;
        this.checkInRecordRepository = checkInRecordRepository;
        this.telemetryClient = telemetryClient;
        this.pricing = pricing;
        this.mapper = mapper;
        this.directory = directory;
    }

    /**
     * JSON điện nước tháng (YYYY-MM) của phòng sinh viên kèm ước tính tiền theo biểu giá. Điện nước tính
     * theo phòng: mọi thành viên đang ở thấy cùng số liệu, từ lúc phòng có người nhận đầu tiên.
     */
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
        ResidencyRecordResponse residency = residencyRecordService.getCurrentOrThrow(studentId);
        String roomCode = residency.roomCode();
        if (roomCode == null || roomCode.isBlank()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Sinh viên chưa có phòng hiện tại");
        }

        VisibleFrom visibleFrom = roomVisibleFrom(visibleFrom(studentId, residency), residency.roomId());
        // Số đo của tháng có mốc cuối giờ thuộc (đầu tháng, đầu tháng sau] theo giờ Việt Nam.
        Instant monthEnd = selectedMonth.plusMonths(1).atDay(1).atStartOfDay(VIETNAM).toInstant();
        ObjectNode result;
        if (visibleFrom == null || !monthEnd.isAfter(visibleFrom.at())) {
            // Chưa nhận phòng, hoặc cả tháng nằm trước mốc vào ở: không gọi IoT, trả mảng rỗng (không 404
            // vì dashboard gọi song song hai tháng).
            result = mapper.createObjectNode();
            result.put("roomCode", roomCode.trim().toUpperCase(Locale.ROOT));
            result.putArray("electricity");
            result.putArray("water");
        } else {
            String raw = telemetryClient.post("rooms/monthly-usage", Map.of(
                    "roomCode", roomCode,
                    "month", selectedMonth.getMonthValue(),
                    "year", selectedMonth.getYear()));
            JsonNode parsed = mapper.readTree(raw);
            if (!(parsed instanceof ObjectNode node)) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Dữ liệu IoT không hợp lệ");
            result = node;
            // Lọc trước khi ước tính để sản lượng và tiền chỉ tính phần sinh viên đang ở.
            keepAfter(result, "electricity", visibleFrom.at());
            keepAfter(result, "water", visibleFrom.at());
        }
        // The existing residency lookup identifies the current room only. Avoid attaching a past
        // month's room estimate to a student who may have moved since that month.
        boolean historical = selectedMonth.isBefore(YearMonth.from(LocalDate.now(VIETNAM)));
        addEstimate(result, "electricity", "ELECTRICITY", "electricityEstimatedCost", selectedMonth, historical);
        addEstimate(result, "water", "WATER", "waterEstimatedCost", selectedMonth, historical);
        result.remove("electricityUnitPrice");
        result.remove("waterUnitPrice");
        result.put("calculationBasis", "ROOM_ESTIMATE");
        if (visibleFrom == null) {
            result.putNull("visibleFrom");
            result.putNull("visibleFromSource");
            result.put("residencyStatus", "NOT_CHECKED_IN");
        } else {
            result.put("visibleFrom", visibleFrom.at().toString());
            result.put("visibleFromSource", visibleFrom.source());
            result.put("residencyStatus", "CHECKED_IN");
        }
        return mapper.writeValueAsString(result);
    }

    /**
     * Mốc bắt đầu xem số đo: giờ hoàn tất biên bản nhận phòng vào phòng hiện tại, làm tròn xuống giờ chẵn
     * (cùng cách {@link RoomUtilityService#startOnCheckIn}). Có biên bản nhưng chưa hoàn tất = chưa nhận
     * phòng. Dữ liệu cũ không có biên bản nào cho phòng này thì dùng ngày hiệu lực của hồ sơ lưu trú.
     */
    private VisibleFrom visibleFrom(String studentId, ResidencyRecordResponse residency) {
        String roomId = residency.roomId();
        if (roomId == null) return null;
        var completed = checkInRecordRepository.findFirstByRegistration_Student_IdAndBed_Room_IdAndStatusOrderByActualCheckInDateDesc(
                        studentId, roomId, CheckInStatus.COMPLETED)
                .filter(record -> record.getActualCheckInDate() != null);
        if (completed.isPresent()) {
            Instant at = completed.get().getActualCheckInDate().toInstant().truncatedTo(ChronoUnit.HOURS);
            return new VisibleFrom(at, "CHECK_IN");
        }
        // Hồ sơ lưu trú và giường OCCUPIED được tạo ngay khi thanh toán, kèm biên bản nhận phòng chờ ký,
        // nên chỉ dùng mốc dự phòng khi phòng này hoàn toàn không có biên bản nhận phòng.
        boolean hasCheckIn = checkInRecordRepository.findFirstByRegistration_Student_IdAndBed_Room_IdOrderByCreatedAtDesc(studentId, roomId)
                .isPresent();
        if (hasCheckIn || residency.effectiveDate() == null) return null;
        return new VisibleFrom(
                residency.effectiveDate().toInstant().truncatedTo(ChronoUnit.HOURS), "RESIDENCY_RECORD");
    }

    /**
     * Mốc xem số đo theo phòng: người xem phải đã nhận phòng (mốc riêng khác null), rồi lùi về giờ nhận
     * phòng sớm nhất của các sinh viên đang ở cùng phòng. Ví dụ A nhận phòng 05/11, B nhận 15/11: cả hai
     * đều thấy số đo của phòng từ 05/11, không phải B thấy lại từ 0.
     */
    private VisibleFrom roomVisibleFrom(VisibleFrom own, String roomId) {
        if (own == null || roomId == null) return own;
        var residents = new HashSet<>(directory.members(roomId));
        return checkInRecordRepository.findByBed_Room_IdAndStatus(roomId, CheckInStatus.COMPLETED).stream()
                .filter(record -> residents.contains(record.studentId()) && record.getActualCheckInDate() != null)
                .map(record -> record.getActualCheckInDate().toInstant().truncatedTo(ChronoUnit.HOURS))
                .min(Comparator.naturalOrder())
                .filter(first -> first.isBefore(own.at()))
                .map(first -> new VisibleFrom(first, "ROOM_CHECK_IN"))
                .orElse(own);
    }

    /** Số đo IoT đóng dấu cuối giờ: chỉ giữ khoảng đo (recordedAt - 1h, recordedAt] nằm sau mốc. */
    private void keepAfter(ObjectNode result, String readingsKey, Instant visibleFrom) {
        JsonNode readings = result.get(readingsKey);
        ArrayNode kept = mapper.createArrayNode();
        if (readings != null && readings.isArray()) {
            for (JsonNode row : readings) {
                Instant recordedAt = recordedAt(row.get("recordedAt"));
                if (recordedAt != null && recordedAt.isAfter(visibleFrom)) kept.add(row);
            }
        }
        result.set(readingsKey, kept);
    }

    /** Thời điểm ghi của chỉ số (số giây hoặc chuỗi ISO); sai thì null. */
    private static Instant recordedAt(JsonNode value) {
        if (value == null) return null;
        try {
            if (value.isNumber()) {
                // Instant ghi dạng số giây (có phần thập phân) khi bật WRITE_DATES_AS_TIMESTAMPS.
                BigDecimal seconds = value.decimalValue();
                return Instant.ofEpochSecond(seconds.longValue(),
                        seconds.remainder(BigDecimal.ONE).movePointRight(9).intValue());
            }
            if (value.isString()) return OffsetDateTime.parse(value.asString()).toInstant();
        } catch (DateTimeException | ArithmeticException exception) {
            return null;
        }
        return null;
    }

    /** Cộng sản lượng các chỉ số và thêm ước tính tiền, trạng thái giá và phiên bản giá vào kết quả. */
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

    /** Mốc bắt đầu được xem dữ liệu và nguồn của mốc. */
    private record VisibleFrom(Instant at, String source) {}
}
