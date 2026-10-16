package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilitySchedule;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Lưu cấu hình, kiểm tra ràng buộc, xem trước mốc, quy định cho sinh viên. */
class RoomUtilityScheduleServiceTests extends RoomUtilityTestBase {
  private static final Instant FUTURE = Instant.now().plus(Duration.ofDays(1));

  /** Cấu hình theo IUH: chốt 00:00 ngày 1, hạn 23:59 ngày 10, ân hạn 5 ngày. */
  private static ScheduleInput iuh() {
    return new ScheduleInput(1, 0, 10, 23, 59, 3, 72, 8, 5, 48, true, 30, 3, 12, true, FUTURE);
  }

  private static ScheduleInput with(
      int closeDay, int dueDay, int dueSoonHours, int grace, int finalHours, int disciplineDays) {
    return new ScheduleInput(
        closeDay, 0, dueDay, 23, 59, 3, dueSoonHours, 8, grace, finalHours, true, disciplineDays, 3, 12, true, FUTURE);
  }

  @Test
  void previewOfIuhConfigurationForNovember() {
    loginStaff();
    var p = scheduleService.preview(new SchedulePreviewInput(iuh(), "2026-11"));
    assertEquals(vn("2026-11-01T00:00"), p.closeAt());
    assertEquals(vn("2026-11-07T23:59"), p.dueSoonAt());
    assertEquals(vn("2026-11-10T23:59"), p.dueAt());
    assertEquals(vn("2026-11-11T08:00"), p.firstDailyReminderAt());
    assertEquals(vn("2026-11-13T23:59"), p.finalWarningAt());
    assertEquals(vn("2026-11-15T23:59"), p.graceEndsAt());
    assertEquals(vn("2026-12-10T23:59"), p.disciplineAt());
    assertEquals(9, p.paymentDays());
  }

  @Test
  void configureStoresEveryRuleAndLegacyPaymentDays() {
    loginStaff();
    var saved = scheduleService.configure(iuh());
    var capture = ArgumentCaptor.forClass(RoomUtilitySchedule.class);
    verify(schedules).save(capture.capture());
    var s = capture.getValue();
    assertEquals(10, s.getDueDayOfMonth());
    assertEquals(59, s.getDueMinute());
    assertEquals(5, s.getGracePeriodDays());
    assertEquals(48, s.getFinalWarningHoursBeforeGraceEnd());
    assertEquals(8, s.getDailyReminderHour());
    assertTrue(s.getSuspensionEnabled());
    assertEquals(30, s.getDisciplineOverdueDays());
    assertEquals(3, s.getDisciplineViolationCount());
    assertEquals(12, s.getDisciplineWindowMonths());
    assertTrue(s.getPaymentDays() >= 9);
    assertEquals(10, saved.dueDayOfMonth());
  }

  @Test
  void configureRejectsInvalidOrder() {
    loginStaff();
    // Nhắc trước hạn dài hơn khoảng từ chốt tới hạn (ngày 1 → ngày 2 chỉ ~48 giờ).
    assertThrows(ApiException.class, () -> scheduleService.configure(with(1, 2, 72, 5, 48, 30)));
    // Cảnh báo cuối không nằm trong ân hạn.
    assertThrows(ApiException.class, () -> scheduleService.configure(with(1, 10, 72, 2, 48, 30)));
    // Kỷ luật không sau ân hạn.
    assertThrows(ApiException.class, () -> scheduleService.configure(with(1, 10, 72, 5, 48, 5)));
    // Thời điểm hiệu lực ở quá khứ.
    var past =
        new ScheduleInput(1, 0, 10, 23, 59, 3, 72, 8, 5, 48, true, 30, 3, 12, true, Instant.now().minusSeconds(60));
    assertThrows(ApiException.class, () -> scheduleService.configure(past));
    verify(schedules, never()).save(any());
  }

  @Test
  void studentCannotConfigure() {
    assertThrows(ApiException.class, () -> scheduleService.configure(iuh()));
  }

  @Test
  void studentPolicyUsesDefaultsWhenNothingConfigured() {
    when(schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(any()))
        .thenReturn(List.of());
    var view = scheduleService.policy();
    assertNull(view.schedule());
    var example = view.example();
    assertEquals(
        example.dueAt().atZone(BillMilestoneCalculator.ZONE).plusDays(5).toInstant(),
        example.graceEndsAt());
    assertEquals(10, example.dueAt().atZone(BillMilestoneCalculator.ZONE).getDayOfMonth());
  }
}
