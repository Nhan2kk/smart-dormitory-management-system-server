package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Các giai đoạn khi chậm đóng, nhắc hằng ngày, ghi lỗi, đề nghị tạm ngưng và kỷ luật. */
class RoomUtilityEscalationServiceTests extends RoomUtilityTestBase {

  @Test
  void paidBillNeverProducesReminder() {
    var b = dueIn(Duration.ofDays(-10));
    b.setStatus("PAID");
    escalation.advance("bill", NOW);
    verifyNoInteractions(outbox, violations);
    assertEquals(RoomUtilityBillStage.PAID, b.getStage());
  }

  @Test
  void dueSoonStartsSeventyTwoHoursBeforeDeadline() {
    var b = dueIn(Duration.ofHours(73));
    escalation.advance("bill", NOW);
    assertNull(b.getDueSoonNotifiedAt());
    assertEquals(RoomUtilityBillStage.IN_TERM, b.getStage());
    verifyNoInteractions(outbox);

    escalation.advance("bill", NOW.plus(Duration.ofHours(2)));
    escalation.advance("bill", NOW.plus(Duration.ofHours(3)));
    assertNotNull(b.getDueSoonNotifiedAt());
    assertEquals(RoomUtilityBillStage.DUE_SOON, b.getStage());
    assertEquals("PENDING", b.getStatus());
    assertEquals(List.of("ROOM_UTILITY:bill:DUE_SOON"), sentEvents());
  }

  @Test
  void overdueOpensPaymentToEveryMemberAndNotifiesStaffOnce() {
    var b = dueIn(Duration.ofMinutes(-1));
    escalation.advance("bill", NOW);
    escalation.advance("bill", NOW.plusSeconds(60));
    assertEquals("OVERDUE", b.getStatus());
    assertEquals(RoomUtilityBillStage.OVERDUE_IN_GRACE, b.getStage());
    assertEquals(
        List.of("ROOM_UTILITY:bill:OVERDUE", "ROOM_UTILITY:bill:STAFF_OVERDUE"), sentEvents());
    assertTrue(sent(":OVERDUE").getContent().contains("hết ân hạn"));
  }

  @Test
  void dailyReminderOncePerDayFromTheDayAfterDueAtConfiguredHour() {
    // Hạn 23:59 ngày 10/11 (giờ Việt Nam), nhắc hằng ngày lúc 08:00.
    var b = withMilestones(vn("2026-11-10T23:59"), RoomUtilityPolicy.DEFAULT);
    escalation.advance("bill", vn("2026-11-11T00:05"));
    escalation.advance("bill", vn("2026-11-11T07:59"));
    assertFalse(sentEvents().stream().anyMatch(id -> id.contains(":DAILY:")));

    escalation.advance("bill", vn("2026-11-11T08:00"));
    escalation.advance("bill", vn("2026-11-11T15:00"));
    escalation.advance("bill", vn("2026-11-12T09:30"));
    var daily = sentEvents().stream().filter(id -> id.contains(":DAILY:")).toList();
    assertEquals(
        List.of("ROOM_UTILITY:bill:DAILY:2026-11-11", "ROOM_UTILITY:bill:DAILY:2026-11-12"), daily);
    var first = sent(":DAILY:2026-11-11");
    assertTrue(first.getTitle().contains("quá hạn 1 ngày"));
    assertTrue(first.getContent().contains("Hết ân hạn lúc 23:59 15/11/2026"));
    assertTrue(first.isReminder());
    assertTrue(first.getRecipientIds().contains("s1") && first.getRecipientIds().contains("s2"));
    assertEquals(LocalDate.parse("2026-11-12"), b.getLastDailyReminderOn());
  }

  @Test
  void finalWarningBeforeGraceEndMentionsReportDeadline() {
    var b = withMilestones(vn("2026-11-10T23:59"), RoomUtilityPolicy.DEFAULT);
    escalation.advance("bill", vn("2026-11-13T23:58"));
    assertNull(b.getFinalWarningNotifiedAt());
    escalation.advance("bill", vn("2026-11-13T23:59"));
    assertEquals(RoomUtilityBillStage.GRACE_FINAL_WARNING, b.getStage());
    var warning = sent(":FINAL_WARNING");
    assertTrue(warning.getContent().contains("23:59 15/11/2026"));
    assertTrue(warning.getContent().contains("gửi báo cáo"));
    assertTrue(warning.getContent().contains("tạm ngưng điện nước"));
    assertTrue(sentEvents().contains("ROOM_UTILITY:bill:STAFF_FINAL_WARNING"));
    verifyNoInteractions(violations);
  }

  @Test
  void graceEndWithoutReportRecordsEveryMemberAndProposesSuspension() {
    var b = withMilestones(vn("2026-11-10T23:59"), RoomUtilityPolicy.DEFAULT);
    escalation.advance("bill", vn("2026-11-15T23:59"));
    var saved = savedViolations();
    assertEquals(
        Set.of("s1", "s2"),
        saved.stream().map(RoomUtilityViolation::studentId).collect(Collectors.toSet()));
    assertTrue(saved.stream().allMatch(v -> v.getReason() == ViolationReason.ROOM_UNPAID));
    assertTrue(saved.stream().allMatch(v -> v.getStatus() == ViolationStatus.ACTIVE));
    assertEquals(5, saved.getFirst().getOverdueDays());
    assertEquals(ViolationTarget.ROOM, b.getViolationTarget());
    assertEquals(RoomUtilityBillStage.VIOLATION_RECORDED, b.getStage());
    assertEquals(RoomServiceState.SUSPENSION_PROPOSED, b.getServiceState());
    assertTrue(sentEvents().contains("ROOM_UTILITY:bill:SUSPENSION_PROPOSED"));

    // Quét lại không ghi lỗi trùng.
    escalation.advance("bill", vn("2026-11-16T00:01"));
    verify(violations, times(2)).save(any());
  }

  @Test
  void suspensionDisabledInConfigurationSkipsProposal() {
    var noSuspension =
        new RoomUtilityPolicy(1, 0, 10, 23, 59, 10, 3, 72, 8, 5, 48, false, 30, 3, 12);
    var b = withMilestones(vn("2026-11-10T23:59"), noSuspension);
    escalation.advance("bill", vn("2026-11-16T00:00"));
    assertNotNull(b.getViolationRecordedAt());
    assertEquals(RoomServiceState.NORMAL, b.getServiceState());
  }

  @Test
  void pendingReportHoldsViolationUntilStaffReviews() {
    var b = withMilestones(vn("2026-11-10T23:59"), RoomUtilityPolicy.DEFAULT);
    var pending = report("s2", "s1", UtilityReportStatus.PENDING);
    when(reports.findByBill_IdOrderByCreatedAtAsc("bill")).thenReturn(List.of(pending));
    when(reports.findById(pending.getId())).thenReturn(Optional.of(pending));

    escalation.advance("bill", vn("2026-11-16T00:00"));
    assertEquals(RoomUtilityBillStage.VIOLATION_PENDING_REVIEW, b.getStage());
    assertNotNull(b.getViolationReviewHeldAt());
    verify(violations, never()).save(any());
    assertTrue(sentEvents().contains("ROOM_UTILITY:bill:STAFF_REVIEW_HELD"));

    // Nhắc BQL hằng ngày khi còn báo cáo chặn việc ghi lỗi.
    escalation.advance("bill", vn("2026-11-16T09:00"));
    assertTrue(sentEvents().contains("ROOM_UTILITY:bill:STAFF_REVIEW_PENDING:2026-11-16"));

    // BQL chấp nhận báo cáo: ghi lỗi ngay, chỉ cho trưởng phòng.
    clock.fixAt(vn("2026-11-16T10:00"));
    loginStaff();
    reportService.review(
        new fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.ReportReview(
            pending.getId(), UtilityReportStatus.ACCEPTED, "Đã đối chiếu tin nhắn thu tiền"));
    var saved = savedViolations();
    assertEquals(1, saved.size());
    assertEquals("s1", saved.getFirst().studentId());
    assertEquals(ViolationReason.REPRESENTATIVE_COLLECTED, saved.getFirst().getReason());
    assertEquals(pending.getId(), saved.getFirst().reportId());
    assertEquals(ViolationTarget.REPORTED_MEMBERS, b.getViolationTarget());
    assertEquals(RoomUtilityBillStage.VIOLATION_RECORDED, b.getStage());
    assertTrue(sent(":VIOLATION_ROOM").getRecipientIds().contains("s2"));
    assertFalse(sent(":VIOLATION_ROOM").getRecipientIds().contains("s1"));
  }

  @Test
  void acceptedMemberReportOnlyRecordsThatMember() {
    withMilestones(vn("2026-11-10T23:59"), RoomUtilityPolicy.DEFAULT);
    when(reports.findByBill_IdOrderByCreatedAtAsc("bill"))
        .thenReturn(List.of(report("s1", "s2", UtilityReportStatus.ACCEPTED)));
    escalation.advance("bill", vn("2026-11-16T00:00"));
    var saved = savedViolations();
    assertEquals(List.of("s2"), saved.stream().map(RoomUtilityViolation::studentId).toList());
    assertEquals(ViolationReason.MEMBER_NOT_CONTRIBUTED, saved.getFirst().getReason());
  }

  @Test
  void rejectedReportIsIgnoredAndWholeRoomIsRecorded() {
    withMilestones(vn("2026-11-10T23:59"), RoomUtilityPolicy.DEFAULT);
    when(reports.findByBill_IdOrderByCreatedAtAsc("bill"))
        .thenReturn(List.of(report("s2", "s1", UtilityReportStatus.REJECTED)));
    escalation.advance("bill", vn("2026-11-16T00:00"));
    assertEquals(2, savedViolations().size());
  }

  @Test
  void disciplineProposedAfterThirtyOverdueDays() {
    var b = withMilestones(vn("2026-11-10T23:59"), RoomUtilityPolicy.DEFAULT);
    escalation.advance("bill", vn("2026-12-10T23:58"));
    assertNull(b.getDisciplineProposedAt());
    escalation.advance("bill", vn("2026-12-10T23:59"));
    escalation.advance("bill", vn("2026-12-11T10:00"));
    assertEquals(RoomUtilityBillStage.DISCIPLINE_PROPOSED, b.getStage());
    var capture = ArgumentCaptor.forClass(RoomUtilityDisciplineProposal.class);
    verify(proposals).save(capture.capture());
    assertEquals(DisciplineReason.OVERDUE_TOO_LONG, capture.getValue().getReason());
    assertNull(capture.getValue().studentId());
    assertTrue(sentEvents().contains("ROOM_UTILITY:bill:STAFF_DISCIPLINE"));
  }

  @Test
  void repeatedViolationsAreCountedPerStudentIgnoringRevoked() {
    withMilestones(vn("2026-11-10T23:59"), RoomUtilityPolicy.DEFAULT);
    var active = new RoomUtilityViolation();
    active.setStatus(ViolationStatus.ACTIVE);
    var legacy = new RoomUtilityViolation(); // dữ liệu cũ: status null = ACTIVE
    var revoked = new RoomUtilityViolation();
    revoked.setStatus(ViolationStatus.REVOKED);
    // s1 có 3 lỗi còn hiệu lực (tính cả lỗi vừa ghi), s2 chỉ có 2 lỗi hiệu lực + 1 lỗi đã thu hồi.
    when(violations.findByStudent_IdAndCreatedAtAfter(eq("s1"), any()))
        .thenReturn(List.of(active, legacy, active));
    when(violations.findByStudent_IdAndCreatedAtAfter(eq("s2"), any()))
        .thenReturn(List.of(active, revoked, active));
    escalation.advance("bill", vn("2026-11-16T00:00"));
    var capture = ArgumentCaptor.forClass(RoomUtilityDisciplineProposal.class);
    verify(proposals).save(capture.capture());
    assertEquals("s1", capture.getValue().studentId());
    assertEquals(DisciplineReason.REPEATED_VIOLATIONS, capture.getValue().getReason());
    assertEquals(3, capture.getValue().getViolationCount());
    assertTrue(sentEvents().contains("ROOM_UTILITY:bill:REPEAT:s1"));
  }

  @Test
  void serverDownAcrossManyMilestonesProcessesThemInOnePass() {
    var b = withMilestones(vn("2026-11-10T23:59"), RoomUtilityPolicy.DEFAULT);
    escalation.advance("bill", vn("2026-11-20T10:00"));
    assertNotNull(b.getOverdueNotifiedAt());
    assertNotNull(b.getViolationRecordedAt());
    // Cảnh báo cuối đã mất ý nghĩa (đã qua hết ân hạn) nên không gửi.
    assertNull(b.getFinalWarningNotifiedAt());
    assertEquals(RoomUtilityBillStage.VIOLATION_RECORDED, b.getStage());
  }

  @Test
  void legacyBillWithoutMilestonesIsFilledFromItsDueDate() {
    var b = bill();
    b.setDueAt(vn("2026-11-10T17:00"));
    when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    escalation.advance("bill", vn("2026-11-11T09:00"));
    assertEquals(vn("2026-11-15T17:00"), b.getGraceEndsAt());
    // Lúc phát hành chưa có cấu hình: ghi snapshot "dùng mặc định" để lần quét sau không tra lại.
    assertEquals(RoomUtilityPolicy.DEFAULT_SCHEDULE_ID, b.scheduleId());
    assertEquals(vn("2026-11-10T17:00"), b.getDueAt());
    assertEquals(RoomUtilityBillStage.OVERDUE_IN_GRACE, b.getStage());
  }

  @Test
  void repeatThresholdComesFromTheBillsOwnScheduleSnapshot() {
    // Hóa đơn chụp phiên bản "snapshot" (2 lỗi/12 tháng) lúc chốt. Phát hành trễ sau khi BQL đổi
    // cấu hình sang 5 lỗi: vẫn phải dùng ngưỡng 2 lỗi của phiên bản đã chụp.
    var snapshot = new RoomUtilitySchedule();
    snapshot.setId("snapshot");
    snapshot.setDisciplineViolationCount(2);
    snapshot.setDisciplineWindowMonths(12);
    var later = new RoomUtilitySchedule();
    later.setId("later");
    later.setDisciplineViolationCount(5);
    when(schedules.findById("snapshot")).thenReturn(Optional.of(snapshot));
    lenient()
        .when(schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(any()))
        .thenReturn(List.of(later));
    var b = withMilestones(vn("2026-11-10T23:59"), RoomUtilityPolicy.DEFAULT);
    b.setSchedule(EntityReferenceFixtures.reference(RoomUtilitySchedule.class, "snapshot"));
    var active = new RoomUtilityViolation();
    active.setStatus(ViolationStatus.ACTIVE);
    when(violations.findByStudent_IdAndCreatedAtAfter(any(), any()))
        .thenReturn(List.of(active, active));
    escalation.advance("bill", vn("2026-11-16T00:00"));
    // Cả s1 và s2 đều có 2 lỗi = ngưỡng của phiên bản đã chụp.
    verify(proposals, times(2)).save(any());
  }

  @Test
  void billSnapshottedWithDefaultsIgnoresScheduleCreatedLater() {
    // Lúc chốt chưa có cấu hình nên hóa đơn dùng mặc định (3 lỗi). Sau đó BQL tạo cấu hình 2 lỗi có
    // hiệu lực trước ngày phát hành trễ: không được áp ngưỡng 2 lỗi cho hóa đơn này.
    var later = new RoomUtilitySchedule();
    later.setId("later");
    later.setDisciplineViolationCount(2);
    later.setDisciplineWindowMonths(12);
    lenient()
        .when(schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(any()))
        .thenReturn(List.of(later));
    var b = withMilestones(vn("2026-11-10T23:59"), RoomUtilityPolicy.DEFAULT);
    b.setSchedule(EntityReferenceFixtures.reference(RoomUtilitySchedule.class, RoomUtilityPolicy.DEFAULT_SCHEDULE_ID));
    var active = new RoomUtilityViolation();
    active.setStatus(ViolationStatus.ACTIVE);
    when(violations.findByStudent_IdAndCreatedAtAfter(any(), any()))
        .thenReturn(List.of(active, active));
    escalation.advance("bill", vn("2026-11-16T00:00"));
    assertNotNull(b.getViolationRecordedAt());
    verify(proposals, never()).save(any());
    verify(schedules, never()).findById(any());
  }
}
