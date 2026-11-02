package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.dashboard.AdminDashboardRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.dashboard.AdminDashboardResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.repository.AdminDashboardQueryRepository.PaidAmount;
import fit.se.smartdormitorymanagementsystemserver.repository.AdminDashboardQueryRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Tổng hợp số liệu dashboard admin từ DB nghiệp vụ và chuỗi điện nước của IoT service. */
@Service
public class AdminDashboardService {
    private static final Logger LOGGER = LoggerFactory.getLogger(AdminDashboardService.class);
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final long MAX_RANGE_DAYS = 366;
    private static final int EXPIRING_WITHIN_DAYS = 30;
    private static final int INCIDENT_LIMIT = 4;

    private final AdminDashboardQueryRepository queries;
    private final UtilityTelemetryClient telemetryClient;
    private final ObjectMapper objectMapper;

    /** Tạo dịch vụ bảng điều khiển dùng truy vấn tổng hợp và client IoT. */
    public AdminDashboardService(
            AdminDashboardQueryRepository queries, UtilityTelemetryClient telemetryClient, ObjectMapper objectMapper) {
        this.queries = queries;
        this.telemetryClient = telemetryClient;
        this.objectMapper = objectMapper;
    }

    /** Một mốc trên trục thời gian: [start, end) theo ngày, hoặc một giờ trong ngày khi {@code hour >= 0}. */
    private record Bucket(LocalDate start, LocalDate end, int hour) {
        /** Nhãn thời gian của khoảng: ngày, hoặc ngày kèm giờ. */
        String timestamp() {
            return hour >= 0 ? "%sT%02d:00".formatted(start, hour) : start.toString();
        }
    }

    /**
     * Số liệu tổng quan: giường, phòng, sinh viên, việc chờ xử lý, đợt đăng ký đang mở,
     * thu tiền, điện nước theo khoảng thời gian, sự cố IoT và cảnh báo hết kỳ ở.
     */
    @Transactional(readOnly = true)
    public AdminDashboardResponse getOverview(AdminDashboardRequest request) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        LocalDate today = LocalDate.now(VN_ZONE);
        LocalDate from = parseDate(request == null ? null : request.from(), today.withDayOfMonth(1), "from");
        LocalDate to = parseDate(request == null ? null : request.to(), today, "to");
        if (to.isBefore(from)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
        }
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days > MAX_RANGE_DAYS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Khoảng thời gian tối đa 1 năm");
        }

        String granularity = granularityOf(days);
        LocalDate previousFrom = from.minusDays(days);
        List<Bucket> buckets = buildBuckets(from, to, granularity);

        // Doanh thu: lấy một lần cho cả kỳ trước và kỳ này rồi chia theo ngày/giờ (giờ Việt Nam).
        Map<String, BigDecimal> revenueByHour = new HashMap<>();
        Map<LocalDate, BigDecimal> revenueByDay = new HashMap<>();
        for (PaidAmount paid : queries.findPaidAmounts(startOf(previousFrom), startOf(to.plusDays(1)))) {
            if (paid.paidAt() == null || paid.amount() == null) continue;
            var local = paid.paidAt().atZoneSameInstant(VN_ZONE);
            revenueByDay.merge(local.toLocalDate(), paid.amount(), BigDecimal::add);
            revenueByHour.merge(local.toLocalDate() + "T" + local.getHour(), paid.amount(), BigDecimal::add);
        }

        Map<String, double[]> usage = loadUtilityUsage(previousFrom, to, granularity.equals("hour"));
        boolean utilityAvailable = usage != null;

        List<AdminDashboardResponse.TrendPoint> trend = new ArrayList<>();
        BigDecimal revenue = BigDecimal.ZERO;
        BigDecimal previousRevenue = BigDecimal.ZERO;
        for (Bucket bucket : buckets) {
            Bucket previous = new Bucket(bucket.start().minusDays(days), bucket.end().minusDays(days), bucket.hour());
            BigDecimal current = sumRevenue(bucket, revenueByDay, revenueByHour);
            BigDecimal before = sumRevenue(previous, revenueByDay, revenueByHour);
            revenue = revenue.add(current);
            previousRevenue = previousRevenue.add(before);
            double[] currentUsage = utilityAvailable ? sumUsage(bucket, usage) : null;
            double[] previousUsage = utilityAvailable ? sumUsage(previous, usage) : null;
            trend.add(new AdminDashboardResponse.TrendPoint(
                    bucket.timestamp(), current,
                    currentUsage == null ? null : currentUsage[0],
                    currentUsage == null ? null : currentUsage[1],
                    before,
                    previousUsage == null ? null : previousUsage[0],
                    previousUsage == null ? null : previousUsage[1]));
        }

        OffsetDateTime rangeStart = startOf(from);
        OffsetDateTime rangeEnd = startOf(to.plusDays(1));
        AdminDashboardResponse.Payments payments = new AdminDashboardResponse.Payments(
                revenue,
                queries.sumPendingInRange(rangeStart, rangeEnd, now),
                queries.sumOverdueInRange(rangeStart, rangeEnd, now));

        return new AdminDashboardResponse(
                now, from.toString(), to.toString(), granularity,
                findOpenCampaign(now),
                buildSnapshot(now),
                revenue, previousRevenue,
                utilityAvailable, trend,
                queries.countBedsByBuilding().stream()
                        .map(row -> new AdminDashboardResponse.BuildingOccupancy(
                                row.building(), row.occupied(), row.available(), row.capacity()))
                        .toList(),
                buildPendingTasks(today),
                payments,
                queries.countUnresolvedIncidents(),
                queries.findTopUnresolvedIncidents(INCIDENT_LIMIT).stream()
                        .map(incident -> new AdminDashboardResponse.Incident(
                                incident.getId(), incident.getType(), incident.getSeverity(),
                                incident.getRoomCode(), incident.getLastDetectedAt()))
                        .toList(),
                stayTermAlerts != null ? stayTermAlerts.build(today) : AdminDashboardResponse.TermAlerts.empty());
    }

    private StayTermAlerts stayTermAlerts;

    /** Gắn bộ cảnh báo hết kỳ ở (không bắt buộc). */
    @Autowired(required = false)
    void setStayTermAlerts(StayTermAlerts stayTermAlerts) {
        this.stayTermAlerts = stayTermAlerts;
    }

    /** Số giường theo trạng thái, sức chứa, tỷ lệ lấp đầy và số sinh viên đang ở. */
    private AdminDashboardResponse.Snapshot buildSnapshot(OffsetDateTime now) {
        Map<BedStatus, Long> beds = queries.countBedsByStatus();
        long capacity = beds.values().stream().mapToLong(Long::longValue).sum();
        Object[] overdue = queries.sumOverdueBills(now);
        return new AdminDashboardResponse.Snapshot(
                beds.getOrDefault(BedStatus.OCCUPIED, 0L),
                capacity,
                beds.getOrDefault(BedStatus.AVAILABLE, 0L),
                beds.getOrDefault(BedStatus.MAINTENANCE, 0L),
                toDecimal(overdue[0]),
                ((Number) overdue[1]).longValue());
    }

    /** Số việc đang chờ: chuyển phòng, trả phòng, sửa chữa, sự cố, đơn đăng ký. */
    private List<AdminDashboardResponse.PendingTask> buildPendingTasks(LocalDate today) {
        return List.of(
                new AdminDashboardResponse.PendingTask("roomTransfers", queries.countOpenRoomTransfers()),
                new AdminDashboardResponse.PendingTask("roomCheckouts", queries.countOpenRoomCheckouts()),
                new AdminDashboardResponse.PendingTask("maintenance", queries.countOpenMaintenanceRequests()),
                new AdminDashboardResponse.PendingTask("expiringRecords",
                        queries.countResidentsExpiringBetween(today, today.plusDays(EXPIRING_WITHIN_DAYS))));
    }

    /** Đợt đăng ký đang mở (nếu có). */
    private AdminDashboardResponse.Campaign findOpenCampaign(OffsetDateTime now) {
        for (RegistrationCampaign campaign : queries.findCampaignsInWindow(now)) {
            if ("OPEN".equals(RegistrationCampaignService.status(campaign, now))) {
                return new AdminDashboardResponse.Campaign(
                        campaign.getId(), campaign.getName(), campaign.getRegistrationEnd());
            }
        }
        return null;
    }

    /**
     * Gọi IoT service lấy tổng điện nước theo ngày (hoặc theo giờ khi xem một ngày) cho cả kỳ trước và kỳ này.
     * Trả {@code null} khi IoT không phản hồi để dashboard vẫn hiển thị các số liệu khác.
     */
    private Map<String, double[]> loadUtilityUsage(LocalDate from, LocalDate to, boolean hourly) {
        try {
            String body = telemetryClient.post("usage-series", Map.of(
                    "from", from.toString(), "to", to.toString(), "unit", hourly ? "HOUR" : "DAY"));
            Map<String, double[]> usage = new HashMap<>();
            for (JsonNode point : objectMapper.readTree(body).path("points")) {
                String bucket = point.path("bucket").asString();
                // IoT trả giờ dạng "YYYY-MM-DDTHH"; chuẩn hóa về khóa "YYYY-MM-DDTH" giống doanh thu.
                if (hourly && bucket.length() == 13) {
                    bucket = bucket.substring(0, 11) + Integer.parseInt(bucket.substring(11));
                }
                usage.put(bucket, new double[] {
                        point.path("electricityKwh").asDouble(0), point.path("waterM3").asDouble(0)});
            }
            return usage;
        } catch (ApiException exception) {
            return null;
        } catch (RuntimeException exception) {
            LOGGER.warn("Cannot read IoT usage series: {}", exception.getMessage());
            return null;
        }
    }

    /** Tiền thu được trong một khoảng (giờ hoặc ngày). */
    private static BigDecimal sumRevenue(
            Bucket bucket, Map<LocalDate, BigDecimal> byDay, Map<String, BigDecimal> byHour) {
        if (bucket.hour() >= 0) return byHour.getOrDefault(bucket.start() + "T" + bucket.hour(), BigDecimal.ZERO);
        BigDecimal total = BigDecimal.ZERO;
        for (LocalDate day = bucket.start(); day.isBefore(bucket.end()); day = day.plusDays(1)) {
            total = total.add(byDay.getOrDefault(day, BigDecimal.ZERO));
        }
        return total;
    }

    /** Điện, nước tiêu thụ trong một khoảng (giờ hoặc ngày). */
    private static double[] sumUsage(Bucket bucket, Map<String, double[]> usage) {
        if (bucket.hour() >= 0) {
            double[] value = usage.get(bucket.start() + "T" + bucket.hour());
            return value == null ? new double[2] : new double[] {round(value[0], 3), round(value[1], 4)};
        }
        double electricity = 0;
        double water = 0;
        for (LocalDate day = bucket.start(); day.isBefore(bucket.end()); day = day.plusDays(1)) {
            double[] value = usage.get(day.toString());
            if (value == null) continue;
            electricity += value[0];
            water += value[1];
        }
        return new double[] {round(electricity, 3), round(water, 4)};
    }

    /** Cùng quy tắc với frontend: 1 ngày → giờ, ≤ 31 ngày → ngày, ≤ 120 ngày → tuần, còn lại → tháng. */
    private static String granularityOf(long days) {
        if (days <= 1) return "hour";
        if (days <= 31) return "day";
        if (days <= 120) return "week";
        return "month";
    }

    /** Các khoảng thời gian của biểu đồ theo đơn vị giờ hoặc ngày. */
    private static List<Bucket> buildBuckets(LocalDate from, LocalDate to, String granularity) {
        List<Bucket> buckets = new ArrayList<>();
        if (granularity.equals("hour")) {
            for (int hour = 0; hour < 24; hour++) buckets.add(new Bucket(from, from.plusDays(1), hour));
            return buckets;
        }
        LocalDate endExclusive = to.plusDays(1);
        LocalDate cursor = from;
        while (cursor.isBefore(endExclusive)) {
            LocalDate next = switch (granularity) {
                case "day" -> cursor.plusDays(1);
                case "week" -> cursor.plusDays(7);
                default -> cursor.withDayOfMonth(1).plusMonths(1);
            };
            buckets.add(new Bucket(cursor, next.isAfter(endExclusive) ? endExclusive : next, -1));
            cursor = next;
        }
        return buckets;
    }

    /** Đầu ngày theo giờ Việt Nam. */
    private static OffsetDateTime startOf(LocalDate date) {
        return date.atStartOfDay(VN_ZONE).toOffsetDateTime();
    }

    /** Ngày từ chuỗi yyyy-MM-dd; rỗng thì giá trị mặc định, sai thì 400. */
    private static LocalDate parseDate(String value, LocalDate fallback, String field) {
        if (value == null || value.isBlank()) return fallback;
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trường " + field + " phải có dạng YYYY-MM-DD");
        }
    }

    /** Số thập phân từ giá trị truy vấn; không phải số thì 0. */
    private static BigDecimal toDecimal(Object value) {
        if (value instanceof BigDecimal decimal) return decimal;
        if (value instanceof Number number) return new BigDecimal(number.toString());
        return BigDecimal.ZERO;
    }

    /** Làm tròn tới số chữ số thập phân cho trước. */
    private static double round(double value, int digits) {
        double factor = Math.pow(10, digits);
        return Math.round(value * factor) / factor;
    }
}
