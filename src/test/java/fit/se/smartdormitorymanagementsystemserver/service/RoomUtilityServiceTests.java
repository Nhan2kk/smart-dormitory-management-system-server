package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.service.payment.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class RoomUtilityServiceTests {
  @Mock RoomRepository rooms;
  @Mock BedRepository beds;
  @Mock UserRepository users;
  @Mock RoomUtilityAccountRepository accounts;
  @Mock RoomUtilityScheduleRepository schedules;
  @Mock RoomUtilityBillRepository bills;
  @Mock RoomUtilityHandoverRepository handovers;
  @Mock RoomUtilityPaymentAttemptRepository attempts;
  @Mock CurrentUserService current;
  @Mock UtilityTelemetryClient telemetry;
  @Mock UtilityPricingService pricing;
  @Mock RoomUtilityNotificationRepository outbox;
  @Mock AuditLogService audit;
  @Mock PaymentCodeGenerator codes;
  @Mock VietQrUrlBuilder qr;
  @Mock RoomUtilityReportRepository reports;
  @Mock RoomUtilityViolationRepository violations;
  @Mock AttachmentService attachments;
  RoomUtilityService service;
  RoomUtilityAccount account;
  Room room;
  User actor;

  @BeforeEach
  void setup() {
    var config = new SepayProperties();
    config.setEnabled(true);
    service =
        new RoomUtilityService(
            rooms,
            beds,
            users,
            accounts,
            schedules,
            bills,
            handovers,
            attempts,
            current,
            telemetry,
            pricing,
            new ObjectMapper(),
            outbox,
            audit,
            config,
            codes,
            qr,
            reports,
            violations,
            attachments);
    room = new Room();
    room.setId("room");
    room.setCode("A101");
    account = new RoomUtilityAccount();
    account.setRoomId("room");
    account.setRepresentativeId("s1");
    account.setLastClosedAt(Instant.parse("2026-01-01T00:00:00Z"));
    actor = new User();
    actor.setId("s1");
    actor.setRole(UserRole.STUDENT);
    lenient().when(rooms.findUtilityLockedById("room")).thenReturn(Optional.of(room));
    lenient().when(accounts.findById("room")).thenReturn(Optional.of(account));
    lenient().when(current.getCurrentUserId()).thenAnswer(i -> actor.getId());
    lenient().when(current.requireCurrentUser()).thenReturn(actor);
    lenient()
        .when(beds.findByRoomIdOrderByCodeAsc("room"))
        .thenReturn(List.of(bed("s1"), bed("s2")));
  }

  private Bed bed(String id) {
    var b = new Bed();
    b.setStudentId(id);
    b.setStatus(BedStatus.OCCUPIED);
    return b;
  }

  private RoomUtilityBill bill() {
    var b = new RoomUtilityBill();
    b.setId("bill");
    b.setRoomId("room");
    b.setRoomCode("A101");
    b.setMemberIds("s1,s2");
    b.setStatus("PENDING");
    b.setPeriodFrom(Instant.parse("2026-01-01T00:00:00Z"));
    b.setPeriodTo(Instant.parse("2026-02-01T00:00:00Z"));
    b.setIssuedAt(Instant.now().minusSeconds(10000));
    b.setDueAt(Instant.now().plusSeconds(3600));
    b.setAmount(BigDecimal.valueOf(250000));
    return b;
  }

  @Test
  void monthEndUsesLastDayInVietnam() {
    assertEquals(
        Instant.parse("2026-02-27T17:00:00Z"),
        RoomUtilityService.closeAt(YearMonth.of(2026, 2), 31, 0));
    assertEquals(
        Instant.parse("2028-02-28T17:00:00Z"),
        RoomUtilityService.closeAt(YearMonth.of(2028, 2), 31, 0));
  }

  @Test
  void representativeCannotLeaveBeforeSuccessorAccepts() {
    account.setProposedRepresentativeId("s2");
    assertThrows(ApiException.class, () -> service.assertDeparture("room", "s1", false));
    account.setRepresentativeId("s2");
    assertDoesNotThrow(() -> service.assertDeparture("room", "s1", false));
  }

  @Test
  void cannotNominateOutsideRoomOrYourself() {
    assertThrows(ApiException.class, () -> service.propose(new Assignment("room", "outsider")));
    assertThrows(ApiException.class, () -> service.propose(new Assignment("room", "s1")));
  }

  @Test
  void acceptanceMustComeFromNomineeAndUpdatesResponsibility() {
    account.setProposedRepresentativeId("s2");
    assertThrows(ApiException.class, () -> service.respond("room", true));
    actor.setId("s2");
    account.setDebtConfirmedAt(Instant.now());
    service.respond("room", true);
    assertEquals("s2", account.getRepresentativeId());
    assertNull(account.getProposedRepresentativeId());
    assertNull(account.getDebtConfirmedAt());
    verify(handovers).save(any());
    verify(outbox).save(any());
  }

  @Test
  void departedNomineeCannotAccept() {
    actor.setId("s3");
    account.setProposedRepresentativeId("s3");
    assertThrows(ApiException.class, () -> service.respond("room", true));
    assertEquals("s1", account.getRepresentativeId());
  }

  @Test
  void administratorCanReplaceAfterExplicitConfirmation() {
    account.setProposedRepresentativeId("s3");
    account.setDebtConfirmedAt(Instant.now());
    service.assign(new Assignment("room", "s2", true, "s1"));
    assertEquals("s2", account.getRepresentativeId());
    assertNull(account.getProposedRepresentativeId());
    assertNull(account.getDebtConfirmedAt());
    verify(handovers).save(any());
    verify(outbox).save(any());
  }

  @Test
  void staleConfirmationDoesNotOverwriteAnotherAppointment() {
    assertThrows(
        ApiException.class,
        () -> service.assign(new Assignment("room", "s2", true, "previous-representative")));
    assertEquals("s1", account.getRepresentativeId());
    verifyNoInteractions(handovers, outbox);
  }

  @Test
  void emptyRoomRepresentativeCanBeAssignedWithoutConfirmation() {
    account.setRepresentativeId(null);
    service.assign(new Assignment("room", "s2"));
    assertEquals("s2", account.getRepresentativeId());
  }

  @Test
  void confirmedReplacementStillRequiresCurrentResident() {
    assertThrows(
        ApiException.class, () -> service.assign(new Assignment("room", "outsider", true, "s1")));
    assertEquals("s1", account.getRepresentativeId());
  }

  @Test
  void administratorCannotSilentlyReplaceCurrentRepresentative() {
    assertThrows(ApiException.class, () -> service.assign(new Assignment("room", "s2")));
  }

  @Test
  void outstandingRoomDebtRequiresStaffConfirmationAtApproval() {
    when(bills.findByRoomIdOrderByPeriodToDesc("room")).thenReturn(List.of(bill()));
    assertThrows(ApiException.class, () -> service.assertDeparture("room", "s2", true));
    account.setDebtConfirmedAt(Instant.now());
    assertDoesNotThrow(() -> service.assertDeparture("room", "s2", true));
  }

  @Test
  void newlyIssuedBillInvalidatesPreviousDebtConfirmation() {
    var bill = bill();
    bill.setIssuedAt(Instant.now());
    account.setDebtConfirmedAt(Instant.now().minusSeconds(60));
    when(bills.findByRoomIdOrderByPeriodToDesc("room")).thenReturn(List.of(bill));
    assertThrows(ApiException.class, () -> service.assertDeparture("room", "s2", true));
  }

  @Test
  void finalResidentMustSettleEvenIfStaffConfirmedDebt() {
    when(beds.findByRoomIdOrderByCodeAsc("room")).thenReturn(List.of(bed("s1")));
    when(bills.findByRoomIdOrderByPeriodToDesc("room")).thenReturn(List.of(bill()));
    account.setDebtConfirmedAt(Instant.now());
    assertThrows(ApiException.class, () -> service.assertDeparture("room", "s1", true));
  }

  @Test
  void finalResidentNeedsCurrentCutoff() {
    when(beds.findByRoomIdOrderByCodeAsc("room")).thenReturn(List.of(bed("s1")));
    assertFalse(service.canDepart("room", "s1"));
    account.setLastClosedAt(Instant.now().truncatedTo(java.time.temporal.ChronoUnit.HOURS));
    var finalBill = bill();
    finalBill.setStatus("PAID");
    finalBill.setFinalSettlement(true);
    finalBill.setPeriodTo(account.getLastClosedAt());
    when(bills.findByRoomIdOrderByPeriodToDesc("room")).thenReturn(List.of(finalBill));
    assertTrue(service.canDepart("room", "s1"));
  }

  @Test
  void paidBillNeverProducesReminder() {
    var b = bill();
    b.setStatus("PAID");
    when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    service.remind("bill");
    verifyNoInteractions(outbox);
  }

  @Test
  void reminderIsIdempotentAndOverdueNotifiesStaff() {
    var b = bill();
    b.setDueAt(Instant.now().minusSeconds(60));
    when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    service.remind("bill");
    service.remind("bill");
    assertEquals("OVERDUE", b.getStatus());
    // Một thông báo cho phòng và một cho BQL; lần quét sau không gửi lại.
    verify(outbox, times(2)).save(any());
  }

  @Test
  void beforeDeadlineSendsOnlyAppropriateReminder() {
    var b = bill();
    b.setDueAt(Instant.now().plusSeconds(800));
    when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    service.remind("bill");
    service.remind("bill");
    // Trong 72 giờ cuối: chỉ một cảnh báo mức 1, không còn nhắc 1 ngày/15 phút như trước.
    assertNotNull(b.getLevel1WarnedAt());
    assertEquals(1, b.getWarningLevel());
    verify(outbox).save(any());
  }

  @Test
  void wrongAmountNeverMarksRoomBillPaid() {
    var b = bill();
    when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    var a = new RoomUtilityPaymentAttempt();
    a.setBillId("bill");
    assertEquals(SepayReviewReason.AMOUNT_MISMATCH, service.settle(a, 249999, 1));
    assertEquals("PENDING", b.getStatus());
    verifyNoInteractions(outbox);
  }

  @Test
  void duplicatePaymentGoesToReview() {
    var b = bill();
    b.setStatus("PAID");
    when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    var a = new RoomUtilityPaymentAttempt();
    a.setBillId("bill");
    assertEquals(SepayReviewReason.ALREADY_PAID, service.settle(a, 250000, 2));
    verifyNoInteractions(outbox);
  }

  @Test
  void lateQrAfterHandoverSettlesOriginalRoomBill() {
    var b = bill();
    when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    var a = new RoomUtilityPaymentAttempt();
    a.setId("attempt");
    a.setBillId("bill");
    a.setStudentId("s1");
    a.setStatus("EXPIRED");
    account.setRepresentativeId("s2");
    assertNull(service.settle(a, 250000, 7));
    assertEquals("PAID", b.getStatus());
    assertEquals("s1", b.getPaidBy());
    assertEquals(7L, b.getSepayTransactionId());
    verify(outbox).save(any());
  }

  @Test
  void webhookAnonymousContextDoesNotRequireLoggedInStudent() {
    var context = org.springframework.security.core.context.SecurityContextHolder.getContext();
    context.setAuthentication(
        new org.springframework.security.authentication.AnonymousAuthenticationToken(
            "key",
            "anonymousUser",
            List.of(
                new org.springframework.security.core.authority.SimpleGrantedAuthority(
                    "ROLE_ANONYMOUS"))));
    try {
      var b = bill();
      when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
      var a = new RoomUtilityPaymentAttempt();
      a.setId("attempt");
      a.setBillId("bill");
      a.setStudentId("s1");
      assertNull(service.settle(a, 250000, 99));
      verify(current, never()).requireCurrentUser();
    } finally {
      org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }
  }

  @Test
  void repeatedIssueReturnsOriginalBillWithoutBillingAgain() {
    var b = bill();
    account.setLastClosedAt(b.getPeriodTo());
    when(bills.findByRoomIdOrderByPeriodToDesc("room")).thenReturn(List.of(b));
    var result = service.issueInternal(new Issue("room", b.getPeriodTo(), false));
    assertEquals("bill", result.id());
    verifyNoInteractions(telemetry);
    verify(bills, never()).save(any());
  }

  @Test
  void ordinaryMemberCannotCreateQr() {
    actor.setId("s2");
    var b = bill();
    when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    assertThrows(ApiException.class, () -> service.payment("bill"));
    verifyNoInteractions(codes);
  }

  @Test
  void historicalMemberCanSeeOldBillButCannotSeeAnotherRoomsBill() {
    actor.setId("past");
    var old = bill();
    old.setMemberIds("past,s1");
    var other = bill();
    other.setId("other");
    when(bills.findAll()).thenReturn(List.of(old, other));
    assertEquals(
        List.of("bill"),
        service.search(new Search(null, false)).stream()
            .map(
                fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.Bill
                    ::id)
            .toList());
  }

  @Test
  void cannotResetBaselineAndRebillPastPeriod() {
    assertThrows(
        ApiException.class,
        () -> service.initialize(new Initialize("room", Instant.parse("2025-01-01T00:00:00Z"))));
    assertThrows(
        ApiException.class,
        () -> service.preview(new Issue("room", Instant.parse("2025-12-01T00:00:00Z"), false)));
    verifyNoInteractions(telemetry);
  }

  @Test
  void noNewUsageAllowsZeroFinalSettlementWithoutRebilling() {
    when(beds.findByRoomIdOrderByCodeAsc("room")).thenReturn(List.of(bed("s1")));
    var result = service.preview(new Issue("room", account.getLastClosedAt(), true));
    assertEquals(BigDecimal.ZERO, result.amount());
    assertEquals(result.from(), result.to());
    verifyNoInteractions(telemetry);
  }

  @Test
  void issuesOneImmutableRoomBillFromCompleteReadingsAndTariffs() {
    var schedule = new RoomUtilitySchedule();
    schedule.setPaymentDays(7);
    schedule.setDueHour(17);
    when(schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(any()))
        .thenReturn(List.of(schedule));
    when(telemetry.post(anyString(), any()))
        .thenReturn("{\"complete\":true,\"electricityKwh\":100,\"waterM3\":5}");
    var tariff = new UtilityTariffVersion();
    tariff.setId("tariff");
    when(pricing.tariffAt(anyString(), any())).thenReturn(tariff);
    when(pricing.calculate(any(), any()))
        .thenAnswer(
            call -> {
              BigDecimal quantity = call.getArgument(1);
              return new fit.se.smartdormitorymanagementsystemserver.dto.utilitytariff.TariffDtos
                  .Calculation(
                  quantity,
                  quantity.multiply(BigDecimal.valueOf(1000)),
                  "CONFIGURED",
                  "tariff",
                  List.of());
            });
    var result =
        service.issueInternal(new Issue("room", Instant.parse("2026-02-01T00:00:00Z"), false));
    assertEquals(new BigDecimal("105000"), result.amount());
    assertEquals("PENDING", result.status());
    var capture = ArgumentCaptor.forClass(RoomUtilityBill.class);
    verify(bills).save(capture.capture());
    assertEquals("s1,s2", capture.getValue().getMemberIds());
    assertTrue(capture.getValue().getPricingSnapshot().contains("telemetry"));
    assertEquals(result.periodTo(), account.getLastClosedAt());
    assertTrue(result.dueAt().isAfter(Instant.now()));
  }

  @Test
  void representativeCreatesQrForEntireRoomAmount() {
    var b = bill();
    when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    when(codes.nextRoomUtility()).thenReturn("KTX02345678");
    var result = service.payment("bill");
    assertEquals(250000, result.amount());
    assertEquals("KTX02345678", result.paymentCode());
    var capture = ArgumentCaptor.forClass(RoomUtilityPaymentAttempt.class);
    verify(attempts).save(capture.capture());
    assertEquals("s1", capture.getValue().getStudentId());
    assertEquals("bill", capture.getValue().getBillId());
  }

  @Test
  void missingMeterDataBlocksBillWithoutAdvancingCutoff() {
    var schedule = new RoomUtilitySchedule();
    schedule.setPaymentDays(7);
    when(schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(any()))
        .thenReturn(List.of(schedule));
    when(telemetry.post(anyString(), any())).thenReturn("{\"complete\":false}");
    assertThrows(
        ApiException.class,
        () ->
            service.issueInternal(new Issue("room", Instant.parse("2026-02-01T00:00:00Z"), false)));
    assertEquals(Instant.parse("2026-01-01T00:00:00Z"), account.getLastClosedAt());
    verify(bills, never()).save(any());
  }

  // ── Luồng cảnh báo / ghi lỗi / thu tiền mặt ──────────────────────────────

  private static final Instant NOW = Instant.parse("2026-11-05T10:00:00Z");

  private RoomUtilityBill dueIn(Duration untilDue) {
    var b = bill();
    b.setIssuedAt(NOW.minus(Duration.ofDays(10)));
    b.setDueAt(NOW.plus(untilDue));
    lenient().when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    lenient().when(bills.findById("bill")).thenReturn(Optional.of(b));
    return b;
  }

  private List<String> sentEvents() {
    var capture = ArgumentCaptor.forClass(RoomUtilityNotification.class);
    verify(outbox, atLeast(0)).save(capture.capture());
    return capture.getAllValues().stream().map(RoomUtilityNotification::getId).toList();
  }

  @Test
  void level1WarningStartsSeventyTwoHoursBeforeDeadline() {
    var b = dueIn(Duration.ofHours(73));
    service.escalate("bill", NOW);
    assertNull(b.getLevel1WarnedAt());
    verifyNoInteractions(outbox);

    service.escalate("bill", NOW.plus(Duration.ofHours(2)));
    assertNotNull(b.getLevel1WarnedAt());
    assertEquals(1, b.getWarningLevel());
    assertEquals("PENDING", b.getStatus());
    assertEquals(List.of("ROOM_UTILITY:bill:LEVEL1"), sentEvents());
  }

  @Test
  void overdueOpensPaymentToEveryMemberAndNotifiesStaff() {
    var b = dueIn(Duration.ofMinutes(-1));
    service.escalate("bill", NOW);
    assertEquals("OVERDUE", b.getStatus());
    assertEquals(1, b.getWarningLevel());
    assertNull(b.getLevel2WarnedAt());
    assertEquals(
        List.of("ROOM_UTILITY:bill:OVERDUE", "ROOM_UTILITY:bill:STAFF_OVERDUE"), sentEvents());

    actor.setId("s2");
    when(codes.nextRoomUtility()).thenReturn("KTX00000002");
    assertEquals(250000, service.payment("bill").amount());
  }

  @Test
  void level2WarningAfterTwoOverdueDaysMentionsReportDeadline() {
    var b = dueIn(Duration.ofDays(-2).minusMinutes(1));
    service.escalate("bill", NOW);
    assertEquals(2, b.getWarningLevel());
    assertNotNull(b.getLevel2WarnedAt());
    assertNull(b.getViolationRecordedAt());
    verifyNoInteractions(violations);
    var capture = ArgumentCaptor.forClass(RoomUtilityNotification.class);
    verify(outbox, times(4)).save(capture.capture());
    var level2 =
        capture.getAllValues().stream()
            .filter(n -> n.getId().equals("ROOM_UTILITY:bill:LEVEL2"))
            .findFirst()
            .orElseThrow();
    assertTrue(level2.getContent().contains("báo trên ứng dụng trước"));
    assertTrue(level2.getRecipientIds().contains("s1"));
    assertTrue(level2.getRecipientIds().contains("s2"));
  }

  @Test
  void withoutReportEveryRoomMemberGetsViolationAfterFourDays() {
    var b = dueIn(Duration.ofDays(-4).minusMinutes(1));
    service.escalate("bill", NOW);
    var capture = ArgumentCaptor.forClass(RoomUtilityViolation.class);
    verify(violations, times(2)).save(capture.capture());
    assertEquals(
        Set.of("s1", "s2"),
        capture.getAllValues().stream()
            .map(RoomUtilityViolation::getStudentId)
            .collect(java.util.stream.Collectors.toSet()));
    assertTrue(capture.getAllValues().stream().allMatch(v -> "ROOM_UNPAID".equals(v.getReason())));
    assertEquals("ROOM", b.getViolationTarget());
    assertNotNull(b.getViolationRecordedAt());

    // Quét lại không ghi lỗi trùng.
    service.escalate("bill", NOW.plusSeconds(60));
    verify(violations, times(2)).save(any());
  }

  @Test
  void reportedRepresentativeIsTheOnlyOneRecorded() {
    var b = dueIn(Duration.ofDays(-4).minusMinutes(1));
    var report = new RoomUtilityReport();
    report.setReporterId("s2");
    report.setRepresentativeId("s1");
    when(reports.findByBillIdOrderByCreatedAtAsc("bill")).thenReturn(List.of(report));
    service.escalate("bill", NOW);
    var capture = ArgumentCaptor.forClass(RoomUtilityViolation.class);
    verify(violations).save(capture.capture());
    assertEquals("s1", capture.getValue().getStudentId());
    assertEquals("REPRESENTATIVE_COLLECTED", capture.getValue().getReason());
    assertEquals("REPRESENTATIVE", b.getViolationTarget());
    assertTrue(sentEvents().contains("ROOM_UTILITY:bill:VIOLATION_ROOM"));
  }

  @Test
  void level3AfterFifteenDaysOrThirdOverduePeriod() {
    var late = dueIn(Duration.ofDays(-15).minusMinutes(1));
    service.escalate("bill", NOW);
    assertEquals(3, late.getWarningLevel());
    assertNotNull(late.getLevel3FlaggedAt());
    assertTrue(sentEvents().contains("ROOM_UTILITY:bill:STAFF_LEVEL3"));
  }

  @Test
  void thirdOverduePeriodInYearEscalatesImmediately() {
    var b = dueIn(Duration.ofMinutes(-1));
    when(bills.countByRoomIdAndOverdueNotifiedAtAfter(eq("room"), any())).thenReturn(3L);
    service.escalate("bill", NOW);
    assertEquals(3, b.getWarningLevel());
    assertNull(b.getViolationRecordedAt());
  }

  @Test
  void thresholdsComeFromScheduleActiveWhenBillWasIssued() {
    var schedule = new RoomUtilitySchedule();
    schedule.setWarningHours(24);
    schedule.setLevel2OverdueDays(1);
    schedule.setViolationOverdueDays(3);
    when(schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(any()))
        .thenReturn(List.of(schedule));
    var b = dueIn(Duration.ofHours(30));
    service.escalate("bill", NOW);
    assertNull(b.getLevel1WarnedAt());
    service.escalate("bill", NOW.plus(Duration.ofHours(7)));
    assertNotNull(b.getLevel1WarnedAt());
    service.escalate("bill", NOW.plus(Duration.ofHours(30)).plus(Duration.ofDays(1)));
    assertEquals(2, b.getWarningLevel());
    assertNull(b.getViolationRecordedAt());
    service.escalate("bill", NOW.plus(Duration.ofHours(30)).plus(Duration.ofDays(3)));
    assertNotNull(b.getViolationRecordedAt());
  }

  @Test
  void paymentStopsEscalation() {
    var b = dueIn(Duration.ofDays(-1));
    b.setStatus("PAID");
    service.escalate("bill", NOW.plus(Duration.ofDays(30)));
    verifyNoInteractions(outbox, violations);
    assertNull(b.getWarningLevel());
  }

  @Test
  void onlyNonRepresentativeMemberMayReportOverdueBillBeforeViolation() {
    var b = dueIn(Duration.ofHours(5));
    actor.setId("s2");
    var input = new ReportInput("bill", "Trưởng phòng đã thu 120.000đ mỗi người từ ngày 01/11");
    assertThrows(ApiException.class, () -> service.report(input));

    b.setStatus("OVERDUE");
    actor.setId("s1");
    assertThrows(ApiException.class, () -> service.report(input));

    actor.setId("s2");
    var saved = service.report(input);
    assertEquals("s1", saved.representativeId());
    verify(reports).save(any());

    when(reports.existsByBillIdAndReporterId("bill", "s2")).thenReturn(true);
    assertThrows(ApiException.class, () -> service.report(input));

    b.setViolationRecordedAt(NOW);
    assertThrows(ApiException.class, () -> service.report(input));
  }

  @Test
  void studentSeesOnlyOwnReport() {
    dueIn(Duration.ofDays(-1));
    var mine = new RoomUtilityReport();
    mine.setReporterId("s2");
    mine.setRepresentativeId("s1");
    var other = new RoomUtilityReport();
    other.setReporterId("s3");
    other.setRepresentativeId("s1");
    when(reports.findByBillIdOrderByCreatedAtAsc("bill")).thenReturn(List.of(mine, other));
    actor.setId("s2");
    assertEquals(1, service.reports("bill").size());
  }

  @Test
  void cashPaymentNeedsRoomPayerAndRecordsReceipt() {
    var b = dueIn(Duration.ofDays(-3));
    b.setStatus("OVERDUE");
    actor.setId("staff");
    actor.setRole(UserRole.ADMIN);
    assertThrows(
        ApiException.class,
        () ->
            service.cashPayment(
                new CashPayment("bill", "BL-001", "outsider", null, List.of("proof"))));
    assertEquals("OVERDUE", b.getStatus());

    var result =
        service.cashPayment(new CashPayment("bill", " BL-001 ", "s2", "Nộp tại văn phòng", List.of("proof")));
    verify(attachments, atLeastOnce()).validateExists(List.of("proof"));
    assertEquals("PAID", b.getStatus());
    assertEquals("CASH", b.getPaymentMethod());
    assertEquals("BL-001", b.getCashReceiptNo());
    assertEquals("proof", b.getCashProofIds());
    assertEquals("staff", b.getCashCollectedBy());
    assertEquals("s2", b.getPaidBy());
    assertEquals("PAID", result.status());
    assertThrows(
        ApiException.class,
        () -> service.cashPayment(new CashPayment("bill", "BL-002", null, null, List.of("proof"))));
  }

  @Test
  void configurationRejectsThresholdsOutOfOrder() {
    Instant future = Instant.now().plus(Duration.ofDays(1));
    assertThrows(
        ApiException.class,
        () -> service.configure(new ScheduleInput(25, 0, 10, 17, true, future, 72, 4, 4, 15, 3)));
    assertThrows(
        ApiException.class,
        () -> service.configure(new ScheduleInput(25, 0, 2, 17, true, future, 72, 2, 4, 15, 3)));
    assertThrows(
        ApiException.class,
        () -> service.configure(new ScheduleInput(25, 0, 10, 17, true, future, 72, 2, 4, 4, 3)));
    var saved = service.configure(new ScheduleInput(25, 0, 10, 17, true, future, null, null, null, null, null));
    assertEquals(72, saved.warningHours());
    assertEquals(2, saved.level2OverdueDays());
    assertEquals(4, saved.violationOverdueDays());
    assertEquals(15, saved.level3OverdueDays());
    assertEquals(3, saved.level3OverdueCount());
  }

  @Test
  void billAlreadyMarkedOverdueByOlderVersionStillGetsLevelOne() {
    var b = dueIn(Duration.ofDays(-1));
    b.setStatus("OVERDUE");
    b.setOverdueNotifiedAt(NOW.minus(Duration.ofHours(20)));
    b.setWarningLevel(0);
    service.escalate("bill", NOW);
    assertEquals(1, b.getWarningLevel());
    verifyNoInteractions(outbox);
  }
}
