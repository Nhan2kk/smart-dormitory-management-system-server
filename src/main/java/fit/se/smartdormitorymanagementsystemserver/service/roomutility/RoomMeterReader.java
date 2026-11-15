package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.service.UtilityTelemetryClient;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Chỉ số công tơ hiện tại của phòng (số cộng dồn trên đồng hồ điện/nước, không phải sản lượng của một
 * người). Dùng làm "chỉ số ban đầu" trong biên bản nhận phòng: người nhận sau thấy đúng số đồng hồ đang
 * chạy của phòng; công tơ mới chưa có số đo nào thì là 0.
 */
@Component
public class RoomMeterReader {
  private static final Logger log = LoggerFactory.getLogger(RoomMeterReader.class);
  private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

  private final UtilityTelemetryClient telemetry;
  private final ObjectMapper mapper;

  public RoomMeterReader(UtilityTelemetryClient telemetry, ObjectMapper mapper) {
    this.telemetry = telemetry;
    this.mapper = mapper;
  }

  /** Chỉ số điện (kWh) và nước (m³) của phòng tại một thời điểm. */
  public record MeterSnapshot(BigDecimal electricityKwh, BigDecimal waterM3) {}

  /**
   * Chỉ số công tơ gần nhất không muộn hơn {@code at}: xem tháng hiện tại, chưa có thì lùi một tháng.
   * Phòng chưa từng có số đo trả 0 / 0. Không gọi được IoT thì rỗng (không chặn việc nhận phòng).
   */
  public Optional<MeterSnapshot> at(String roomCode, Instant at) {
    if (roomCode == null || roomCode.isBlank()) return Optional.empty();
    try {
      YearMonth month = YearMonth.from(at.atZone(VIETNAM));
      BigDecimal electricity = null;
      BigDecimal water = null;
      for (int back = 0; back < 2 && (electricity == null || water == null); back++) {
        JsonNode usage = monthlyUsage(roomCode, month.minusMonths(back));
        if (electricity == null) electricity = latest(usage.get("electricity"), "endKwh", at);
        if (water == null) water = latest(usage.get("water"), "endM3", at);
      }
      return Optional.of(
          new MeterSnapshot(
              scale(electricity == null ? BigDecimal.ZERO : electricity),
              scale(water == null ? BigDecimal.ZERO : water)));
    } catch (RuntimeException error) {
      log.warn("Cannot read meter of room {} at {}", roomCode, at, error);
      return Optional.empty();
    }
  }

  private JsonNode monthlyUsage(String roomCode, YearMonth month) {
    String raw =
        telemetry.post(
            "rooms/monthly-usage",
            Map.of("roomCode", roomCode, "month", month.getMonthValue(), "year", month.getYear()));
    return mapper.readTree(raw);
  }

  /** {@code metrics.<field>} của số đo mới nhất có recordedAt ≤ at; không có thì null. */
  private static BigDecimal latest(JsonNode readings, String field, Instant at) {
    if (readings == null || !readings.isArray()) return null;
    Instant best = null;
    BigDecimal value = null;
    for (JsonNode row : readings) {
      Instant recordedAt = recordedAt(row.get("recordedAt"));
      JsonNode metric = row.path("metrics").get(field);
      if (recordedAt == null || recordedAt.isAfter(at) || metric == null || !metric.isNumber())
        continue;
      if (best == null || recordedAt.isAfter(best)) {
        best = recordedAt;
        value = metric.decimalValue();
      }
    }
    return value;
  }

  /** Thời điểm ghi của số đo (số giây hoặc chuỗi ISO); sai thì null. */
  private static Instant recordedAt(JsonNode value) {
    if (value == null) return null;
    try {
      if (value.isNumber()) {
        BigDecimal seconds = value.decimalValue();
        return Instant.ofEpochSecond(
            seconds.longValue(), seconds.remainder(BigDecimal.ONE).movePointRight(9).intValue());
      }
      if (value.isString()) return OffsetDateTime.parse(value.asString()).toInstant();
    } catch (DateTimeException | ArithmeticException error) {
      return null;
    }
    return null;
  }

  private static BigDecimal scale(BigDecimal value) {
    return value.setScale(3, RoundingMode.HALF_UP);
  }
}
