package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityNotification;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilitySchedule;
import java.time.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Lưu cấu hình, kiểm tra ràng buộc, xem trước mốc, quy định cho sinh viên. */
class RoomUtilityScheduleServiceTests extends RoomUtilityTestBase {
  private static final Instant FUTURE = Instant.now().plus(Duration.ofDays(1));

  /** Cấu hình theo IUH: chốt 00:00 ngày 1, hạn 9 ngày sau chốt lúc 23:59 (hết ngày 10), ân hạn 5 ngày. */
  private static ScheduleInput iuh() {
    return new ScheduleInput(1, 0, 9, 23, 59, 72, 8, 5, 48, true, 30, 3, 12, true, FUTURE);
  }

  private static ScheduleInput with(
      int closeDay, int paymentDays, int dueSoonHours, int grace, int finalHours, int disciplineDays) {
    return new ScheduleInput(
        closeDay, 0, paymentDays, 23, 59, dueSoonHours, 8, grace, finalHours, true, disciplineDays, 3, 12, true,
        FUTURE);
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
    assertNull(s.getDueDayOfMonth());
    assertNull(s.getMinPaymentDays());
    assertEquals(9, s.getPaymentDays());
    assertEquals(59, s.getDueMinute());
    assertEquals(5, s.getGracePeriodDays());
    assertEquals(48, s.getFinalWarningHoursBeforeGraceEnd());
    assertEquals(8, s.getDailyReminderHour());
    assertTrue(s.getSuspensionEnabled());
    assertEquals(30, s.getDisciplineOverdueDays());
    assertEquals(3, s.getDisciplineViolationCount());
    assertEquals(12, s.getDisciplineWindowMonths());
    assertNull(saved.dueDayOfMonth());
    assertEquals(9, saved.paymentDays());
  }

  @Test
  void configureAnnouncesOldAndNewScheduleToResidents() {
    loginStaff();
    var old = new RoomUtilitySchedule();
    old.setId("old");
    old.setCloseDay(24);
    old.setCloseHour(14);
    old.setDueDayOfMonth(24);
    old.setDueHour(23);
    old.setDueMinute(59);
    when(schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(any())).thenReturn(List.of(old));
    when(beds.findStudentIdsByStatus(BedStatus.OCCUPIED)).thenReturn(List.of("s1", "s2"));

    scheduleService.configure(iuh());

    var sent = ArgumentCaptor.forClass(RoomUtilityNotification.class);
    verify(outbox).save(sent.capture());
    var n = sent.getValue();
    assertEquals("s1,s2", n.getRecipientIds());
    assertEquals("Thay đổi lịch chốt điện nước", n.getTitle());
    assertTrue(n.getContent().contains("Lịch cũ: chốt chỉ số 14:00 ngày 24 hằng tháng"));
    assertTrue(n.getContent().contains("Lịch mới: chốt chỉ số 00:00 ngày 1 hằng tháng"));
    assertTrue(n.getContent().contains("kỳ chốt đầu tiên theo lịch mới"));
  }

  @Test
  void configureRejectsInvalidOrder() {
    loginStaff();
    // Nhắc trước hạn dài hơn khoảng từ chốt tới hạn (chốt ngày 1, hạn sau 1 ngày chỉ ~48 giờ).
    assertThrows(ApiException.class, () -> scheduleService.configure(with(1, 1, 72, 5, 48, 30)));
    // Cảnh báo cuối không nằm trong ân hạn.
    assertThrows(ApiException.class, () -> scheduleService.configure(with(1, 9, 72, 2, 48, 30)));
    // Kỷ luật không sau ân hạn.
    assertThrows(ApiException.class, () -> scheduleService.configure(with(1, 9, 72, 5, 48, 5)));
    // Hạn đóng rơi vào/sau lần chốt kế tiếp: chốt 00:00 ngày 1, hạn 28 ngày sau = 23:59 01/03 (sau chốt 01/03).
    assertThrows(ApiException.class, () -> scheduleService.configure(with(1, 28, 72, 5, 48, 30)));
    // Thời điểm hiệu lực ở quá khứ.
    var past =
        new ScheduleInput(1, 0, 9, 23, 59, 72, 8, 5, 48, true, 30, 3, 12, true, Instant.now().minusSeconds(60));
    assertThrows(ApiException.class, () -> scheduleService.configure(past));
    verify(schedules, never()).save(any());
  }

  @Test
  void longestDueThatStaysBeforeTheNextCloseIsAccepted() {
    loginStaff();
    // Chốt ngày 1: hạn 27 ngày sau = 23:59 28/02, vẫn trước lần chốt 00:00 01/03 ở tháng ngắn nhất.
    scheduleService.configure(with(1, 27, 72, 5, 48, 30));
    verify(schedules).save(any());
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

  /** Phiên bản cấu hình chốt ngày {@code closeDay} lúc 0 giờ, hiệu lực từ {@code from} (giờ VN). */
  private static RoomUtilitySchedule version(String id, int closeDay, String from) {
    var s = new RoomUtilitySchedule();
    s.setId(id);
    s.setCloseDay(closeDay);
    s.setCloseHour(0);
    s.setEffectiveFrom(vn(from));
    return s;
  }

  @Test
  void switchingCloseDayStillClosesThePendingPeriodOfTheOldSchedule() {
    // Lịch cũ chốt ngày 1; lịch mới chốt ngày 20, hiệu lực từ 05/11. Kỳ 01/11 chưa chốt được.
    when(schedules.findAll())
        .thenReturn(
            List.of(version("old", 1, "2026-01-01T00:00"), version("new", 20, "2026-11-05T00:00")));
    Instant now = vn("2026-11-25T10:00");
    // Phải chốt kỳ 01/11 của lịch cũ trước, không nhảy thẳng tới 20/11.
    assertEquals(
        Optional.of(vn("2026-11-01T00:00")),
        scheduleService.nextCutoff(vn("2026-10-01T00:00"), now));
    assertEquals(
        Optional.of(vn("2026-11-20T00:00")),
        scheduleService.nextCutoff(vn("2026-11-01T00:00"), now));
    assertEquals(Optional.empty(), scheduleService.nextCutoff(vn("2026-11-20T00:00"), now));
  }

  @Test
  void cutoffOnlyCountsWhenItsOwnVersionIsInEffect() {
    // Lịch mới (ngày 20) hiệu lực từ 25/11: 20/11 chưa thuộc lịch mới, 01/12 không còn thuộc lịch cũ.
    when(schedules.findAll())
        .thenReturn(
            List.of(version("old", 1, "2026-01-01T00:00"), version("new", 20, "2026-11-25T00:00")));
    assertEquals(
        Optional.of(vn("2026-12-20T00:00")),
        scheduleService.nextCutoff(vn("2026-11-01T00:00"), vn("2026-12-25T10:00")));
    assertEquals(
        Optional.empty(),
        scheduleService.nextCutoff(vn("2026-11-01T00:00"), vn("2026-12-19T10:00")));
  }

  @Test
  void automaticIssueUsesPerVersionCutoff() {
    var old = version("old", 1, "2026-01-01T00:00");
    old.setAutomaticIssue(true);
    // Mốc nằm trong quá khứ so với giờ thật để automaticIssue (dùng giờ hệ thống) xét tới.
    var next = version("new", 20, "2026-09-05T00:00");
    next.setAutomaticIssue(true);
    when(schedules.findAll()).thenReturn(List.of(old, next));
    when(schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(any()))
        .thenAnswer(
            call -> {
              Instant at = call.getArgument(0);
              return java.util.stream.Stream.of(next, old)
                  .filter(v -> !v.getEffectiveFrom().isAfter(at))
                  .toList();
            });
    account.setLastClosedAt(vn("2026-08-01T00:00"));
    when(telemetry.post(anyString(), any())).thenReturn("{\"complete\":false}");
    // Kỳ kế tiếp là 01/09 (lịch cũ còn hiệu lực): phát hành thử và dừng vì thiếu dữ liệu công tơ.
    assertThrows(ApiException.class, () -> service.automaticIssue("room"));
    var body = ArgumentCaptor.forClass(Object.class);
    verify(telemetry).post(eq("rooms/interval-usage"), (java.util.Map<String, Object>) body.capture());
    assertEquals(vn("2026-09-01T00:00").toString(), ((java.util.Map<?, ?>) body.getValue()).get("to"));
  }
}
