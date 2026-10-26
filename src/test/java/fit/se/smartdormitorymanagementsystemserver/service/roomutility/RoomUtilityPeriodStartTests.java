package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Mốc đầu kỳ theo nhận phòng, cảnh báo chốt thất bại và trạng thái chốt của từng phòng. */
class RoomUtilityPeriodStartTests extends RoomUtilityTestBase {

  private CheckInRecord checkIn(String studentId, String at) {
    var r = new CheckInRecord();
    r.setStudent(EntityReferenceFixtures.reference(Student.class, studentId));
    r.setStatus(CheckInStatus.COMPLETED);
    r.setActualCheckInDate(OffsetDateTime.parse(at));
    return r;
  }

  private void checkedIn(CheckInRecord... records) {
    when(checkIns.findByRoom_IdAndStatus("room", CheckInStatus.COMPLETED)).thenReturn(List.of(records));
  }

  private RoomUtilitySchedule schedule(int closeDay, int closeHour, boolean automatic) {
    var s = new RoomUtilitySchedule();
    s.setId("schedule");
    s.setCloseDay(closeDay);
    s.setCloseHour(closeHour);
    s.setAutomaticIssue(automatic);
    s.setEffectiveFrom(Instant.parse("2020-01-01T00:00:00Z"));
    lenient().when(schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(any())).thenReturn(List.of(s));
    lenient().when(schedules.findAll()).thenReturn(List.of(s));
    return s;
  }

  @Test
  void firstCheckInStartsThePeriodRoundedDownToTheHour() {
    account.setLastClosedAt(null);
    checkedIn(checkIn("s1", "2026-10-05T08:37:00+07:00"));

    service.startOnCheckIn("room", "s1", Instant.parse("2026-10-05T01:37:00Z"));

    assertEquals(Instant.parse("2026-10-05T01:00:00Z"), account.getLastClosedAt());
  }

  @Test
  void laterCheckInJoinsTheRunningPeriod() {
    var running = Instant.parse("2026-10-01T00:00:00Z");
    account.setLastClosedAt(running);
    checkedIn(checkIn("s1", "2026-10-01T07:00:00+07:00"), checkIn("s2", "2026-10-20T09:00:00+07:00"));

    service.startOnCheckIn("room", "s2", Instant.parse("2026-10-20T02:00:00Z"));

    assertEquals(running, account.getLastClosedAt());
  }

  @Test
  void emptyRoomRestartsThePeriodSoVacantDaysAreNotBilled() {
    account.setLastClosedAt(Instant.parse("2026-08-01T00:00:00Z"));
    checkedIn(checkIn("s2", "2026-10-20T09:15:00+07:00"));

    service.startOnCheckIn("room", "s2", Instant.parse("2026-10-20T02:15:00Z"));

    assertEquals(Instant.parse("2026-10-20T02:00:00Z"), account.getLastClosedAt());
  }

  @Test
  void missingStartOnClosingDayIsReportedToStaffOnly() {
    account.setLastClosedAt(null);
    var today = LocalDate.now(BillMilestoneCalculator.ZONE);
    schedule(today.getDayOfMonth(), 0, true);
    checkedIn(checkIn("s1", "2026-10-05T08:00:00+07:00"));

    var error = assertThrows(ApiException.class, () -> service.automaticIssue("room"));
    assertEquals("ROOM_UTILITY_NO_START", error.getCode());
  }

  @Test
  void roomWhereNobodyCheckedInIsSkippedSilently() {
    account.setLastClosedAt(null);
    schedule(LocalDate.now(BillMilestoneCalculator.ZONE).getDayOfMonth(), 0, true);
    checkedIn();

    assertDoesNotThrow(() -> service.automaticIssue("room"));
    verifyNoInteractions(telemetry);
  }

  @Test
  void closingStatusSuggestsStartFromEarliestCheckIn() {
    loginStaff();
    account.setLastClosedAt(null);
    schedule(24, 14, true);
    when(rooms.findAll()).thenReturn(List.of(room));
    checkedIn(checkIn("s2", "2026-10-07T10:20:00+07:00"), checkIn("s1", "2026-10-05T08:37:00+07:00"));

    var status = service.closingStatuses().getFirst();

    assertEquals("ROOM_UTILITY_NO_START", status.issue());
    assertEquals(Instant.parse("2026-10-05T01:00:00Z"), status.suggestedStart());
    assertEquals(2, status.checkedInCount());
  }

  @Test
  void closingStatusNamesTheMissingTariffAndRepresentative() {
    loginStaff();
    schedule(24, 14, true);
    when(rooms.findAll()).thenReturn(List.of(room));
    checkedIn(checkIn("s1", "2026-01-01T07:00:00+07:00"));

    var missingPrice = service.closingStatuses().getFirst();
    assertEquals("ROOM_UTILITY_MISSING_TARIFF", missingPrice.issue());
    assertTrue(missingPrice.message().contains("01/01/2026"));

    account.setRepresentative(null);
    assertEquals("ROOM_UTILITY_NO_REPRESENTATIVE", service.closingStatuses().getFirst().issue());
  }

  @Test
  void initializeManyWritesEveryConfirmedRoom() {
    loginStaff();
    account.setLastClosedAt(null);

    var result = service.initializeMany(List.of(new Initialize("room", Instant.parse("2026-10-05T01:00:00Z"))));

    assertEquals(1, result.size());
    assertEquals(Instant.parse("2026-10-05T01:00:00Z"), account.getLastClosedAt());
  }
}
