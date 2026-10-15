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
            qr);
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
    verify(outbox, times(3)).save(any());
  }

  @Test
  void beforeDeadlineSendsOnlyAppropriateReminder() {
    var b = bill();
    b.setDueAt(Instant.now().plusSeconds(800));
    when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    service.remind("bill");
    service.remind("bill");
    assertNotNull(b.getMinuteReminderAt());
    assertNull(b.getDayReminderAt());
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
}
