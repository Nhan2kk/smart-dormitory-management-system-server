package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import static org.junit.jupiter.api.Assertions.*;

import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.time.*;
import org.junit.jupiter.api.Test;

/** Tính hạn đóng và các mốc theo giờ Việt Nam. */
class BillMilestoneCalculatorTests {
  private final BillMilestoneCalculator calculator = new BillMilestoneCalculator(EntityReferenceFixtures.resolver());

  private static Instant vn(String localDateTime) {
    return LocalDateTime.parse(localDateTime).atZone(BillMilestoneCalculator.ZONE).toInstant();
  }

  private static RoomUtilityPolicy policy(int closeDay, Integer dueDay, int legacyDays) {
    return new RoomUtilityPolicy(closeDay, 0, dueDay, 23, 59, legacyDays, 3, 72, 8, 5, 48, true, 30, 3, 12);
  }

  @Test
  void dueCountsDaysFromTheCloseDate() {
    var p = new RoomUtilityPolicy(25, 0, null, 23, 59, 9, null, 72, 8, 5, 48, true, 30, 3, 12);
    Instant close = vn("2026-11-25T00:00");
    assertEquals(vn("2026-12-04T23:59"), calculator.dueAt(p, close, close));
  }

  @Test
  void lateIssueWithoutMinimumCountsTheSameDaysFromIssue() {
    var p = new RoomUtilityPolicy(1, 0, null, 23, 59, 9, null, 72, 8, 5, 48, true, 30, 3, 12);
    Instant close = vn("2026-11-01T00:00");
    // Phát hành trễ ngày 06/11: vẫn có đủ 9 ngày, hạn 23:59 15/11 thay vì 10/11.
    assertEquals(vn("2026-11-15T23:59"), calculator.dueAt(p, close, vn("2026-11-06T09:00")));
  }

  @Test
  void dueDayInSameMonthAfterClose() {
    var p = policy(1, 10, 0);
    Instant close = vn("2026-11-01T00:00");
    assertEquals(vn("2026-11-10T23:59"), calculator.dueAt(p, close, close));
  }

  @Test
  void dueDayNotAfterCloseMovesToNextMonth() {
    var p = policy(25, 5, 0);
    Instant close = vn("2026-11-25T00:00");
    assertEquals(vn("2026-12-05T23:59"), calculator.dueAt(p, close, close));
    // Hạn trùng ngày chốt cũng sang tháng sau.
    var same = policy(10, 10, 0);
    Instant close10 = vn("2026-11-10T00:00");
    assertEquals(vn("2026-12-10T23:59"), calculator.dueAt(same, close10, close10));
  }

  @Test
  void dueDayClampedToShortMonth() {
    var p = policy(1, 31, 0);
    Instant close = vn("2027-02-01T00:00");
    assertEquals(vn("2027-02-28T23:59"), calculator.dueAt(p, close, close));
  }

  @Test
  void lateIssueStillGetsMinimumPaymentDays() {
    var p = policy(1, 10, 0);
    Instant close = vn("2026-11-01T00:00");
    // Thiếu dữ liệu công tơ, phát hành trễ ngày 09/11: hạn lùi tới 12/11 23:59.
    assertEquals(vn("2026-11-12T23:59"), calculator.dueAt(p, close, vn("2026-11-09T10:00")));
  }

  @Test
  void legacyScheduleKeepsOldFormula() {
    var p = policy(25, null, 10);
    Instant close = vn("2026-11-25T00:00");
    assertEquals(vn("2026-12-05T23:59"), calculator.dueAt(p, close, close));
  }

  @Test
  void milestonesKeepDueTimeAcrossDaylightFreeZone() {
    var m = calculator.milestones(RoomUtilityPolicy.DEFAULT, vn("2026-11-10T23:59"));
    assertEquals(vn("2026-11-07T23:59"), m.dueSoonAt());
    assertEquals(vn("2026-11-13T23:59"), m.finalWarningAt());
    assertEquals(vn("2026-11-15T23:59"), m.graceEndsAt());
    assertEquals(vn("2026-12-10T23:59"), m.disciplineAt());
  }

  @Test
  void overdueDaysCountCalendarDaysInVietnam() {
    Instant due = vn("2026-11-10T23:59");
    assertEquals(0, calculator.overdueDays(due, vn("2026-11-10T23:00")));
    assertEquals(1, calculator.overdueDays(due, vn("2026-11-11T00:01")));
    assertEquals(5, calculator.overdueDays(due, vn("2026-11-15T23:59")));
  }

  @Test
  void validationMessagesAreVietnamese() {
    assertTrue(calculator.validate(RoomUtilityPolicy.DEFAULT).isEmpty());
    var tooLongWarning =
        new RoomUtilityPolicy(1, 0, 3, 23, 59, 0, 3, 72, 8, 5, 48, true, 30, 3, 12);
    assertTrue(calculator.validate(tooLongWarning).getFirst().contains("nhắc sắp hết hạn"));
  }
}
