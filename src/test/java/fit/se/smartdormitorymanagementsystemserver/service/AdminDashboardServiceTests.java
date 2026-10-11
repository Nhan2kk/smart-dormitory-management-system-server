package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.dashboard.AdminDashboardRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.dashboard.AdminDashboardResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.repository.AdminDashboardQueryRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.AdminDashboardQueryRepository.PaidAmount;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;

/** Chia mốc thời gian, so sánh kỳ trước và xử lý khi IoT không phản hồi (AdminDashboardService.getOverview). */
class AdminDashboardServiceTests {
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private AdminDashboardQueryRepository queries;
    private UtilityTelemetryClient telemetryClient;
    private AdminDashboardService service;

    @BeforeEach
    void setUp() {
        queries = mock(AdminDashboardQueryRepository.class);
        telemetryClient = mock(UtilityTelemetryClient.class);
        service = new AdminDashboardService(queries, telemetryClient, new ObjectMapper());
        when(queries.countBedsByStatus()).thenReturn(Map.of(BedStatus.OCCUPIED, 8L, BedStatus.AVAILABLE, 1L,
                BedStatus.MAINTENANCE, 1L));
        when(queries.sumOverdueBills(any())).thenReturn(new Object[] {new BigDecimal("500000"), 2L});
        when(queries.sumPendingInRange(any(), any(), any())).thenReturn(BigDecimal.ZERO);
        when(queries.sumOverdueInRange(any(), any(), any())).thenReturn(BigDecimal.ZERO);
    }

    private static OffsetDateTime at(String date, int hour) {
        return LocalDate.parse(date).atTime(hour, 15).atZone(VN).toOffsetDateTime();
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    @Test
    void groupsRevenueAndUsageByDayAndComparesWithPreviousPeriod() {
        // Kỳ 01/10–03/10 (3 ngày) → kỳ trước 28/09–30/09.
        when(queries.findPaidAmounts(any(), any())).thenReturn(List.of(
                new PaidAmount(at("2026-10-02", 9), new BigDecimal("1000000")),
                new PaidAmount(at("2026-10-02", 23), new BigDecimal("500000")),
                new PaidAmount(at("2026-09-29", 10), new BigDecimal("700000"))));
        when(telemetryClient.post(eq("usage-series"), anyMap())).thenReturn("""
                {"unit":"DAY","points":[
                  {"bucket":"2026-10-02","electricityKwh":120.5,"waterM3":3.25},
                  {"bucket":"2026-09-29","electricityKwh":100,"waterM3":2}]}""");

        AdminDashboardResponse response = service.getOverview(new AdminDashboardRequest("2026-10-01", "2026-10-03"));

        assertEquals("day", response.granularity());
        assertEquals(3, response.trend().size());
        AdminDashboardResponse.TrendPoint second = response.trend().get(1);
        assertEquals("2026-10-02", second.timestamp());
        assertMoney("1500000", second.revenue());
        assertMoney("700000", second.previousRevenue());
        assertEquals(120.5, second.electricity());
        assertEquals(2.0, second.previousWater());
        assertMoney("1500000", response.revenue());
        assertMoney("700000", response.previousRevenue());
        assertMoney("1500000", response.payments().paid());
        assertTrue(response.utilityAvailable());
        assertEquals(8, response.snapshot().residents());
        assertEquals(10, response.snapshot().capacity());
    }

    @Test
    void singleDayUsesHourlyBucketsAndPreviousDay() {
        when(queries.findPaidAmounts(any(), any())).thenReturn(List.of(
                new PaidAmount(at("2026-10-11", 8), new BigDecimal("200000")),
                new PaidAmount(at("2026-10-10", 8), new BigDecimal("50000"))));
        when(telemetryClient.post(eq("usage-series"), anyMap())).thenReturn("""
                {"unit":"HOUR","points":[{"bucket":"2026-10-11T08","electricityKwh":4,"waterM3":0.1}]}""");

        AdminDashboardResponse response = service.getOverview(new AdminDashboardRequest("2026-10-11", "2026-10-11"));

        assertEquals("hour", response.granularity());
        assertEquals(24, response.trend().size());
        AdminDashboardResponse.TrendPoint eight = response.trend().get(8);
        assertEquals("2026-10-11T08:00", eight.timestamp());
        assertMoney("200000", eight.revenue());
        assertMoney("50000", eight.previousRevenue());
        assertEquals(4.0, eight.electricity());
    }

    @Test
    void longRangesUseWeeklyAndMonthlyBuckets() {
        when(queries.findPaidAmounts(any(), any())).thenReturn(List.of());
        when(telemetryClient.post(eq("usage-series"), anyMap())).thenReturn("{\"points\":[]}");

        AdminDashboardResponse weekly = service.getOverview(new AdminDashboardRequest("2026-09-01", "2026-10-11"));
        assertEquals("week", weekly.granularity());
        assertEquals(6, weekly.trend().size());
        assertEquals("2026-10-06", weekly.trend().get(5).timestamp());

        AdminDashboardResponse monthly = service.getOverview(new AdminDashboardRequest("2026-01-15", "2026-10-11"));
        assertEquals("month", monthly.granularity());
        assertEquals("2026-01-15", monthly.trend().get(0).timestamp());
        assertEquals("2026-02-01", monthly.trend().get(1).timestamp());
        assertEquals(10, monthly.trend().size());
    }

    @Test
    void keepsDashboardWhenIotIsUnavailable() {
        when(queries.findPaidAmounts(any(), any())).thenReturn(List.of());
        when(telemetryClient.post(eq("usage-series"), anyMap()))
                .thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Chưa thể lấy dữ liệu từ IoT service"));

        AdminDashboardResponse response = service.getOverview(new AdminDashboardRequest("2026-10-01", "2026-10-02"));

        assertFalse(response.utilityAvailable());
        assertNull(response.trend().get(0).electricity());
        assertMoney("0", response.trend().get(0).revenue());
    }

    @Test
    void rejectsInvalidRanges() {
        ApiException reversed = assertThrows(ApiException.class,
                () -> service.getOverview(new AdminDashboardRequest("2026-10-05", "2026-10-01")));
        assertEquals(HttpStatus.BAD_REQUEST, reversed.getStatus());
        assertThrows(ApiException.class,
                () -> service.getOverview(new AdminDashboardRequest("2025-01-01", "2026-10-01")));
        assertThrows(ApiException.class,
                () -> service.getOverview(new AdminDashboardRequest("01/10/2026", "2026-10-02")));
    }
}
