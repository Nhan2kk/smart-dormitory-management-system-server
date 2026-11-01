package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffTier;
import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffVersion;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInRecordRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class StudentUtilitiesServiceTests {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String STUDENT = "student-1";
    private static final String ROOM = "room-new";

    private final ObjectMapper json = new ObjectMapper();
    private final CurrentUserService users = mock(CurrentUserService.class);
    private final ResidencyRecordService residency = mock(ResidencyRecordService.class);
    private final CheckInRecordRepository checkIns = mock(CheckInRecordRepository.class);
    private final UtilityTelemetryClient telemetry = mock(UtilityTelemetryClient.class);
    private final UtilityTariffService pricing = spy(new UtilityTariffService(null, null, null, null, null, null));
    private final StudentUtilitiesService service =
            new StudentUtilitiesService(users, residency, checkIns, telemetry, pricing, json);
    private final YearMonth month = YearMonth.now(VIETNAM);

    @BeforeEach
    void setUp() {
        Student student = mock(Student.class);
        when(student.getId()).thenReturn(STUDENT);
        when(users.getCurrentStudent()).thenReturn(student);
        when(residency.getCurrentOrThrow(STUDENT)).thenReturn(residency(ROOM, "A101", null));
        doReturn(flatTariff("1000")).when(pricing).tariffForMonth(anyString(), any());
        when(checkIns.findFirstByStudent_IdAndRoom_IdAndStatusOrderByActualCheckInDateDesc(
                anyString(), anyString(), any())).thenReturn(Optional.empty());
        when(checkIns.findFirstByStudent_IdAndRoom_IdOrderByCreatedAtDesc(anyString(), anyString()))
                .thenReturn(Optional.empty());
    }

    @Test
    void roundsCheckInDownToHourAndKeepsOnlyReadingsAfterIt() {
        checkedIn(ROOM, at(1, 14, 37));
        iot(reading(at(1, 13, 0), "5"), reading(at(1, 14, 0), "7"), reading(at(1, 15, 0), "2"));

        JsonNode result = call(month);

        assertEquals(at(1, 14, 0).toInstant().toString(), result.get("visibleFrom").asString());
        assertEquals("CHECK_IN", result.get("visibleFromSource").asString());
        assertEquals("CHECKED_IN", result.get("residencyStatus").asString());
        assertEquals(1, result.get("electricity").size());
        assertEquals(at(1, 15, 0).toInstant().toString(), result.get("electricity").get(0).get("recordedAt").asString());
    }

    @Test
    void estimateCountsOnlyConsumptionAfterCheckIn() {
        checkedIn(ROOM, at(1, 9, 20));
        iot(reading(at(1, 9, 0), "100"), reading(at(1, 10, 0), "3"), reading(at(1, 11, 0), "4"));

        JsonNode result = call(month);

        assertEquals(0, new BigDecimal("7").compareTo(result.get("electricityConsumption").decimalValue()));
        assertEquals(0, new BigDecimal("7000").compareTo(result.get("electricityEstimatedCost").decimalValue()));
    }

    @Test
    void monthBeforeCheckInReturnsEmptyWithoutCallingIot() {
        checkedIn(ROOM, at(1, 9, 20));

        JsonNode result = call(month.minusMonths(1));

        assertEquals(0, result.get("electricity").size());
        assertEquals(0, result.get("water").size());
        assertEquals(at(1, 9, 0).toInstant().toString(), result.get("visibleFrom").asString());
        verify(telemetry, never()).post(anyString(), any());
    }

    @Test
    void pendingCheckInIsNotCheckedIn() {
        when(checkIns.findFirstByStudent_IdAndRoom_IdOrderByCreatedAtDesc(STUDENT, ROOM))
                .thenReturn(Optional.of(new CheckInRecord()));
        when(residency.getCurrentOrThrow(STUDENT)).thenReturn(residency(ROOM, "A101", at(1, 8, 0)));

        JsonNode result = call(month);

        assertEquals("NOT_CHECKED_IN", result.get("residencyStatus").asString());
        assertTrue(result.get("visibleFrom").isNull());
        assertEquals(0, result.get("electricity").size());
        assertTrue(result.get("electricityEstimatedCost").isNull());
        assertTrue(result.get("waterEstimatedCost").isNull());
        verify(telemetry, never()).post(anyString(), any());
    }

    @Test
    void legacyStayWithoutAnyCheckInFallsBackToResidencyRecord() {
        when(residency.getCurrentOrThrow(STUDENT)).thenReturn(residency(ROOM, "A101", at(1, 6, 45)));
        iot(reading(at(1, 6, 0), "9"), reading(at(1, 7, 0), "1"));

        JsonNode result = call(month);

        assertEquals("RESIDENCY_RECORD", result.get("visibleFromSource").asString());
        assertEquals("CHECKED_IN", result.get("residencyStatus").asString());
        assertEquals(1, result.get("electricity").size());
    }

    @Test
    void roomTransferUsesCheckInOfCurrentRoom() {
        checkedIn("room-old", at(1, 0, 0).minusMonths(2));
        checkedIn(ROOM, at(1, 16, 5));
        iot(reading(at(1, 12, 0), "2"), reading(at(1, 17, 0), "1"));

        JsonNode result = call(month);

        verify(checkIns).findFirstByStudent_IdAndRoom_IdAndStatusOrderByActualCheckInDateDesc(
                STUDENT, ROOM, CheckInStatus.COMPLETED);
        assertEquals(at(1, 16, 0).toInstant().toString(), result.get("visibleFrom").asString());
        assertEquals(1, result.get("electricity").size());
    }

    private JsonNode call(YearMonth selected) {
        return json.readTree(service.getMyUtilities(selected.toString()));
    }

    private OffsetDateTime at(int day, int hour, int minute) {
        return month.atDay(day).atTime(hour, minute).atZone(VIETNAM).toOffsetDateTime();
    }

    private void checkedIn(String roomId, OffsetDateTime actual) {
        CheckInRecord record = new CheckInRecord();
        record.setStatus(CheckInStatus.COMPLETED);
        record.setActualCheckInDate(actual);
        when(checkIns.findFirstByStudent_IdAndRoom_IdAndStatusOrderByActualCheckInDateDesc(
                STUDENT, roomId, CheckInStatus.COMPLETED)).thenReturn(Optional.of(record));
        when(checkIns.findFirstByStudent_IdAndRoom_IdOrderByCreatedAtDesc(STUDENT, roomId))
                .thenReturn(Optional.of(record));
    }

    private Map<String, Object> reading(OffsetDateTime recordedAt, String kwh) {
        return Map.of("recordedAt", recordedAt.toInstant().toString(),
                "metrics", Map.of("consumptionKwh", new BigDecimal(kwh)));
    }

    @SafeVarargs
    private void iot(Map<String, Object>... electricity) {
        String body = json.writeValueAsString(Map.of(
                "roomCode", "A101", "electricity", electricity, "water", new Object[0]));
        when(telemetry.post(eq("rooms/monthly-usage"), any())).thenReturn(body);
    }

    private static UtilityTariffVersion flatTariff(String price) {
        UtilityTariffVersion tariff = new UtilityTariffVersion();
        UtilityTariffTier tier = new UtilityTariffTier();
        tier.setOrdinal(0);
        tier.setLowerInclusive(BigDecimal.ZERO);
        tier.setUnitPrice(new BigDecimal(price));
        tier.setTariff(tariff);
        tariff.getTiers().add(tier);
        return tariff;
    }

    private static ResidencyRecordResponse residency(String roomId, String roomCode, OffsetDateTime effectiveDate) {
        return new ResidencyRecordResponse(
                "rr-1", "LT-1", STUDENT, "SV001", null, "NEW", null, null, null, null,
                roomId, roomCode, null, null, null, null, null, null, null, null,
                effectiveDate, null, null, null, null, null);
    }
}
