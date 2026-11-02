package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.report.UtilityReportDtos.Request;
import fit.se.smartdormitorymanagementsystemserver.dto.report.UtilityReportDtos.Response;
import fit.se.smartdormitorymanagementsystemserver.dto.report.UtilityReportDtos.Row;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityBillRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Thống kê điện nước cho nhân viên và BQL, tổng hợp từ hóa đơn điện nước phòng đã phát hành. Mỗi kỳ
 * được xếp vào tháng chứa mốc chốt cuối kỳ (giờ Việt Nam); chỉ số và tiền điện/nước lấy từ ảnh chụp
 * giá lúc phát hành nên không đổi khi bảng giá thay đổi sau này.
 */
@Service
public class UtilityReportService {
  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  /** Khoảng lùi để tìm kỳ liền trước của các hóa đơn đầu năm. */
  private static final int PREVIOUS_PERIOD_LOOKBACK_MONTHS = 3;

  private final RoomUtilityBillRepository bills;
  private final RoomRepository rooms;
  private final ObjectMapper mapper;

  /** Tạo dịch vụ báo cáo điện nước. */
  public UtilityReportService(
      RoomUtilityBillRepository bills, RoomRepository rooms, ObjectMapper mapper) {
    this.bills = bills;
    this.rooms = rooms;
    this.mapper = mapper;
  }

  /** Báo cáo điện nước theo năm: từng hóa đơn phòng kèm sản lượng kỳ trước và các năm có dữ liệu. */
  @Transactional(readOnly = true)
  public Response report(Request request) {
    int currentYear = LocalDate.now(VN_ZONE).getYear();
    int year = request == null || request.year() == null ? currentYear : request.year();
    if (year < 2000 || year > currentYear + 1)
      throw new ApiException(HttpStatus.BAD_REQUEST, "Năm thống kê không hợp lệ");

    Instant yearStart = startOfYear(year);
    Instant yearEnd = startOfYear(year + 1);
    Instant lookback =
        yearStart.atZone(VN_ZONE).minusMonths(PREVIOUS_PERIOD_LOOKBACK_MONTHS).toInstant();
    List<RoomUtilityBill> loaded =
        bills.findByPeriodToGreaterThanAndPeriodToLessThanEqualOrderByPeriodToAsc(lookback, yearEnd);

    Map<String, Room> roomById =
        rooms.findAllById(loaded.stream().map(RoomUtilityBill::roomId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Room::getId, Function.identity()));
    Map<String, BigDecimal> previousUsage = previousPeriodUsage(loaded);

    List<Row> rows =
        loaded.stream()
            .filter(b -> b.getPeriodTo().isAfter(yearStart))
            .map(b -> toRow(b, roomById.get(b.roomId()), previousUsage.get(b.getId())))
            .toList();
    return new Response(year, availableYears(currentYear), rows);
  }

  /** Điện tiêu thụ của kỳ thường liền trước cùng phòng, theo id hóa đơn. */
  private Map<String, BigDecimal> previousPeriodUsage(List<RoomUtilityBill> loaded) {
    Map<String, BigDecimal> result = new HashMap<>();
    loaded.stream()
        .filter(b -> !b.isFinalSettlement())
        .collect(Collectors.groupingBy(RoomUtilityBill::roomId))
        .values()
        .forEach(
            roomBills -> {
              roomBills.sort(Comparator.comparing(RoomUtilityBill::getPeriodTo));
              for (int i = 1; i < roomBills.size(); i++)
                result.put(roomBills.get(i).getId(), roomBills.get(i - 1).getElectricityKwh());
            });
    return result;
  }

  /** Một dòng báo cáo từ hóa đơn và ảnh chụp giá/dữ liệu đo. */
  private Row toRow(RoomUtilityBill bill, Room room, BigDecimal previousPeriodKwh) {
    ZonedDateTime period = bill.getPeriodTo().minusSeconds(1).atZone(VN_ZONE);
    JsonNode snapshot = readSnapshot(bill.getPricingSnapshot());
    JsonNode telemetry = snapshot.path("telemetry");
    BigDecimal electricityCost = decimal(snapshot.path("electricity").path("estimatedCost"));
    BigDecimal waterCost = decimal(snapshot.path("water").path("estimatedCost"));
    BigDecimal amount = orZero(bill.getAmount());
    if (electricityCost == null && waterCost == null) {
      // Hóa đơn quyết toán không có bảng giá chi tiết: toàn bộ số tiền coi là tiền điện.
      electricityCost = amount;
      waterCost = BigDecimal.ZERO;
    }
    return new Row(
        bill.getId(),
        bill.roomId(),
        period.getMonthValue(),
        period.getYear(),
        room == null || room.getBuilding() == null ? "" : room.getBuilding().getName(),
        floorLabel(room),
        bill.getRoomCode(),
        decimal(telemetry.path("electricityStartKwh")),
        decimal(telemetry.path("electricityEndKwh")),
        decimal(telemetry.path("waterStartM3")),
        decimal(telemetry.path("waterEndM3")),
        orZero(bill.getElectricityKwh()),
        orZero(bill.getWaterM3()),
        previousPeriodKwh,
        orZero(electricityCost),
        orZero(waterCost),
        BigDecimal.ZERO,
        amount,
        paymentStatus(bill),
        bill.isFinalSettlement());
  }

  /** Các năm có hóa đơn, từ năm có hóa đơn sớm nhất tới năm hiện tại (giảm dần). */
  private List<Integer> availableYears(int currentYear) {
    int first =
        bills.findEarliestPeriodTo()
            .map(t -> t.minusSeconds(1).atZone(VN_ZONE).getYear())
            .orElse(currentYear);
    List<Integer> years =
        new ArrayList<>(IntStream.rangeClosed(Math.min(first, currentYear), currentYear).boxed().toList());
    years.sort(Comparator.reverseOrder());
    return years;
  }

  /** Trạng thái thanh toán: paid, overdue hoặc unpaid. */
  private static String paymentStatus(RoomUtilityBill bill) {
    if (!bill.isUnpaid()) return "paid";
    return RoomUtilityBill.STATUS_OVERDUE.equals(bill.getStatus()) ? "overdue" : "unpaid";
  }

  /** Tên tầng (hoặc ký hiệu). */
  private static String floorLabel(Room room) {
    Floor floor = room == null ? null : room.getFloor();
    if (floor == null) return "";
    return floor.getName() != null && !floor.getName().isBlank() ? floor.getName() : floor.getSymbol();
  }

  /** Đọc ảnh chụp giá dạng JSON; lỗi thì đối tượng rỗng. */
  private JsonNode readSnapshot(String snapshot) {
    if (snapshot == null || snapshot.isBlank()) return mapper.createObjectNode();
    try {
      return mapper.readTree(snapshot);
    } catch (RuntimeException e) {
      return mapper.createObjectNode();
    }
  }

  /** Số thập phân từ nút JSON; không có hoặc sai thì null. */
  private static BigDecimal decimal(JsonNode node) {
    if (node == null || node.isMissingNode() || node.isNull()) return null;
    if (node.isNumber()) return node.decimalValue();
    try {
      return new BigDecimal(node.asText());
    } catch (NumberFormatException e) {
      return null;
    }
  }

  /** Giá trị hoặc 0 nếu null. */
  private static BigDecimal orZero(BigDecimal value) {
    return value == null ? BigDecimal.ZERO : value;
  }

  /** Đầu năm theo giờ Việt Nam. */
  private static Instant startOfYear(int year) {
    return LocalDate.of(year, 1, 1).atStartOfDay(VN_ZONE).toInstant();
  }
}
