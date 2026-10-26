package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.Bill;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.service.RoomUtilityService;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Đại diện, chốt/phát hành, thanh toán, chuyển/trả phòng. */
class RoomUtilityServiceTests extends RoomUtilityTestBase {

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
    account.setProposedRepresentative(EntityReferenceFixtures.reference(Student.class, "s2"));
    assertThrows(ApiException.class, () -> service.assertDeparture("room", "s1", false));
    account.setRepresentative(EntityReferenceFixtures.reference(Student.class, "s2"));
    assertDoesNotThrow(() -> service.assertDeparture("room", "s1", false));
  }

  @Test
  void cannotNominateOutsideRoomOrYourself() {
    assertThrows(ApiException.class, () -> service.propose(new Assignment("room", "outsider")));
    assertThrows(ApiException.class, () -> service.propose(new Assignment("room", "s1")));
  }

  @Test
  void acceptanceMustComeFromNomineeAndUpdatesResponsibility() {
    account.setProposedRepresentative(EntityReferenceFixtures.reference(Student.class, "s2"));
    assertThrows(ApiException.class, () -> service.respond("room", true));
    actor.setId("s2");
    account.setDebtConfirmedAt(Instant.now());
    service.respond("room", true);
    assertEquals("s2", account.representativeId());
    assertNull(account.proposedRepresentativeId());
    assertNull(account.getDebtConfirmedAt());
    verify(handovers).save(any());
    verify(outbox).save(any());
  }

  @Test
  void departedNomineeCannotAccept() {
    actor.setId("s3");
    account.setProposedRepresentative(EntityReferenceFixtures.reference(Student.class, "s3"));
    assertThrows(ApiException.class, () -> service.respond("room", true));
    assertEquals("s1", account.representativeId());
  }

  @Test
  void administratorCanReplaceAfterExplicitConfirmation() {
    loginStaff();
    account.setProposedRepresentative(EntityReferenceFixtures.reference(Student.class, "s3"));
    account.setDebtConfirmedAt(Instant.now());
    service.assign(new Assignment("room", "s2", true, "s1"));
    assertEquals("s2", account.representativeId());
    assertNull(account.proposedRepresentativeId());
    assertNull(account.getDebtConfirmedAt());
    verify(handovers).save(any());
    verify(outbox).save(any());
  }

  @Test
  void staleConfirmationDoesNotOverwriteAnotherAppointment() {
    loginStaff();
    assertThrows(
        ApiException.class,
        () -> service.assign(new Assignment("room", "s2", true, "previous-representative")));
    assertEquals("s1", account.representativeId());
    verifyNoInteractions(handovers, outbox);
  }

  @Test
  void emptyRoomRepresentativeCanBeAssignedWithoutConfirmation() {
    loginStaff();
    account.setRepresentative(null);
    service.assign(new Assignment("room", "s2"));
    assertEquals("s2", account.representativeId());
  }

  @Test
  void confirmedReplacementStillRequiresCurrentResident() {
    loginStaff();
    assertThrows(
        ApiException.class, () -> service.assign(new Assignment("room", "outsider", true, "s1")));
    assertEquals("s1", account.representativeId());
  }

  @Test
  void administratorCannotSilentlyReplaceCurrentRepresentative() {
    loginStaff();
    assertThrows(ApiException.class, () -> service.assign(new Assignment("room", "s2")));
  }

  @Test
  void outstandingRoomDebtRequiresStaffConfirmationAtApproval() {
    when(bills.findByRoom_IdOrderByPeriodToDesc("room")).thenReturn(List.of(bill()));
    assertThrows(ApiException.class, () -> service.assertDeparture("room", "s2", true));
    account.setDebtConfirmedAt(Instant.now());
    assertDoesNotThrow(() -> service.assertDeparture("room", "s2", true));
  }

  @Test
  void newlyIssuedBillInvalidatesPreviousDebtConfirmation() {
    var bill = bill();
    bill.setIssuedAt(Instant.now());
    account.setDebtConfirmedAt(Instant.now().minusSeconds(60));
    when(bills.findByRoom_IdOrderByPeriodToDesc("room")).thenReturn(List.of(bill));
    assertThrows(ApiException.class, () -> service.assertDeparture("room", "s2", true));
  }

  @Test
  void finalResidentMustSettleEvenIfStaffConfirmedDebt() {
    when(beds.findByRoom_IdOrderByCodeAsc("room")).thenReturn(List.of(bed("s1")));
    when(bills.findByRoom_IdOrderByPeriodToDesc("room")).thenReturn(List.of(bill()));
    account.setDebtConfirmedAt(Instant.now());
    assertThrows(ApiException.class, () -> service.assertDeparture("room", "s1", true));
  }

  @Test
  void finalResidentNeedsCurrentCutoff() {
    when(beds.findByRoom_IdOrderByCodeAsc("room")).thenReturn(List.of(bed("s1")));
    assertFalse(service.canDepart("room", "s1"));
    account.setLastClosedAt(Instant.now().truncatedTo(java.time.temporal.ChronoUnit.HOURS));
    var finalBill = bill();
    finalBill.setStatus("PAID");
    finalBill.setFinalSettlement(true);
    finalBill.setPeriodTo(account.getLastClosedAt());
    when(bills.findByRoom_IdOrderByPeriodToDesc("room")).thenReturn(List.of(finalBill));
    assertTrue(service.canDepart("room", "s1"));
  }

  @Test
  void wrongAmountNeverMarksRoomBillPaid() {
    var b = bill();
    when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    var a = new RoomUtilityPaymentAttempt();
    a.setBill(EntityReferenceFixtures.reference(RoomUtilityBill.class, "bill"));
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
    a.setBill(EntityReferenceFixtures.reference(RoomUtilityBill.class, "bill"));
    assertEquals(SepayReviewReason.ALREADY_PAID, service.settle(a, 250000, 2));
    verifyNoInteractions(outbox);
  }

  @Test
  void lateQrAfterHandoverSettlesOriginalRoomBill() {
    var b = bill();
    when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    var a = new RoomUtilityPaymentAttempt();
    a.setId("attempt");
    a.setBill(EntityReferenceFixtures.reference(RoomUtilityBill.class, "bill"));
    a.setStudent(EntityReferenceFixtures.reference(Student.class, "s1"));
    a.setStatus("EXPIRED");
    account.setRepresentative(EntityReferenceFixtures.reference(Student.class, "s2"));
    assertNull(service.settle(a, 250000, 7));
    assertEquals("PAID", b.getStatus());
    assertEquals(RoomUtilityBillStage.PAID, b.getStage());
    assertEquals("s1", b.paidById());
    assertEquals(7L, b.sepayTransactionId());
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
      a.setBill(EntityReferenceFixtures.reference(RoomUtilityBill.class, "bill"));
      a.setStudent(EntityReferenceFixtures.reference(Student.class, "s1"));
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
    when(bills.findByRoom_IdOrderByPeriodToDesc("room")).thenReturn(List.of(b));
    var result = service.issueInternal(new Issue("room", b.getPeriodTo(), false));
    assertEquals("bill", result.id());
    verifyNoInteractions(telemetry);
    verify(bills, never()).save(any());
  }

  @Test
  void ordinaryMemberCannotCreateQrBeforeDue() {
    actor.setId("s2");
    var b = bill();
    when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    assertThrows(ApiException.class, () -> service.payment("bill"));
    verifyNoInteractions(codes);
  }

  @Test
  void anyMemberMayPayOnceOverdue() {
    actor.setId("s2");
    var b = bill();
    b.setStatus("OVERDUE");
    when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    when(codes.nextRoomUtility()).thenReturn("KTX00000002");
    assertEquals(250000, service.payment("bill").amount());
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
        List.of("bill"), service.search(new Search(null, false)).stream().map(Bill::id).toList());
  }

  @Test
  void searchFiltersByStageAndServiceState() {
    loginStaff();
    var inTerm = bill();
    var suspended = bill();
    suspended.setId("suspended");
    suspended.setStatus("OVERDUE");
    suspended.setViolationRecordedAt(NOW);
    suspended.setServiceState(RoomServiceState.SUSPENDED);
    when(bills.findAll()).thenReturn(List.of(inTerm, suspended));
    assertEquals(
        List.of("suspended"),
        service
            .search(
                new Search(
                    null, false, List.of(RoomUtilityBillStage.VIOLATION_RECORDED), null, null))
            .stream()
            .map(Bill::id)
            .toList());
    assertEquals(
        List.of("suspended"),
        service.search(new Search(null, false, null, List.of(RoomServiceState.SUSPENDED), null)).stream()
            .map(Bill::id)
            .toList());
  }

  @Test
  void cannotResetBaselineAndRebillPastPeriod() {
    loginStaff();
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
    loginStaff();
    when(beds.findByRoom_IdOrderByCodeAsc("room")).thenReturn(List.of(bed("s1")));
    var result = service.preview(new Issue("room", account.getLastClosedAt(), true));
    assertEquals(BigDecimal.ZERO, result.amount());
    assertEquals(result.from(), result.to());
    verifyNoInteractions(telemetry);
  }

  private void meterAndTariff() {
    when(telemetry.post(anyString(), any()))
        .thenReturn("{\"complete\":true,\"electricityKwh\":100,\"waterM3\":5}");
    var tariff = new UtilityTariffVersion();
    tariff.setId("tariff");
    when(pricing.tariffForPeriod(anyString(), any())).thenReturn(tariff);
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
  }

  @Test
  void issuesOneImmutableRoomBillWithMilestonesSnapshot() {
    var schedule = new RoomUtilitySchedule();
    schedule.setId("schedule");
    schedule.setCloseDay(1);
    schedule.setDueDayOfMonth(10);
    schedule.setDueHour(23);
    schedule.setDueMinute(59);
    schedule.setGracePeriodDays(5);
    schedule.setDailyReminderHour(8);
    schedule.setSuspensionEnabled(true);
    when(schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(any()))
        .thenReturn(List.of(schedule));
    meterAndTariff();
    var result =
        service.issueInternal(new Issue("room", Instant.parse("2026-02-01T00:00:00Z"), false));
    assertEquals(new BigDecimal("105000"), result.amount());
    assertEquals("PENDING", result.status());
    var capture = ArgumentCaptor.forClass(RoomUtilityBill.class);
    verify(bills).save(capture.capture());
    var saved = capture.getValue();
    assertEquals("s1,s2", saved.getMemberIds());
    assertTrue(saved.getPricingSnapshot().contains("telemetry"));
    assertEquals(result.periodTo(), account.getLastClosedAt());
    // Hạn theo lịch (10/02) đã qua so với hiện tại nên được đẩy tới ít nhất 3 ngày sau phát hành.
    assertTrue(result.dueAt().isAfter(Instant.now().plus(Duration.ofDays(2))));
    assertEquals("schedule", saved.scheduleId());
    assertEquals(saved.getDueAt().atZone(BillMilestoneCalculator.ZONE).plusDays(5).toInstant(), saved.getGraceEndsAt());
    assertEquals(8, saved.getDailyReminderHour());
    assertEquals(RoomUtilityBillStage.IN_TERM, saved.getStage());
    assertEquals(RoomServiceState.NORMAL, saved.getServiceState());
    // Số tiền mỗi người (tham khảo) = 105.000 / 2 làm tròn lên 1.000.
    assertEquals(new BigDecimal("53000"), result.sharePerMember());
    assertTrue(sent(":ISSUED").getContent().contains("53.000 ₫"));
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
    assertEquals("s1", capture.getValue().studentId());
    assertEquals("bill", capture.getValue().billId());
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

  @Test
  void cashPaymentNeedsRoomPayerAndRecordsReceipt() {
    var b = dueIn(Duration.ofDays(-3));
    b.setStatus("OVERDUE");
    loginStaff();
    assertThrows(
        ApiException.class,
        () ->
            service.cashPayment(
                new CashPayment("bill", "BL-001", "outsider", null, List.of("proof"))));
    assertEquals("OVERDUE", b.getStatus());

    var result =
        service.cashPayment(
            new CashPayment("bill", " BL-001 ", "s2", "Nộp tại văn phòng", List.of("proof")));
    verify(attachments, atLeastOnce()).validateExists(List.of("proof"));
    assertEquals("PAID", b.getStatus());
    assertEquals("CASH", b.getPaymentMethod());
    assertEquals("BL-001", b.getCashReceiptNo());
    assertEquals("proof", b.getCashProofIds());
    assertEquals("staff", b.cashCollectedById());
    assertEquals("s2", b.paidById());
    assertEquals("PAID", result.status());
    assertEquals(RoomUtilityBillStage.PAID, result.stage());
    assertThrows(
        ApiException.class,
        () -> service.cashPayment(new CashPayment("bill", "BL-002", null, null, List.of("proof"))));
  }

  @Test
  void billDtoShowsMilestonesNextStepAndWhoMayPay() {
    // DTO tính theo giờ thật, nên hạn đặt tương đối với hiện tại.
    var b = withMilestones(Instant.now().plus(Duration.ofHours(10)), RoomUtilityPolicy.DEFAULT);
    b.setDueSoonNotifiedAt(Instant.now());
    when(bills.findAll()).thenReturn(List.of(b));
    var dto = service.search(new Search(null, false)).getFirst();
    assertEquals(RoomUtilityBillStage.DUE_SOON, dto.stage());
    assertEquals(
        List.of(
            BillMilestoneKey.DUE_SOON,
            BillMilestoneKey.DUE,
            BillMilestoneKey.FINAL_WARNING,
            BillMilestoneKey.GRACE_END,
            BillMilestoneKey.DISCIPLINE),
        dto.milestones().stream().map(Milestone::key).toList());
    assertEquals(BillMilestoneKey.DUE, dto.nextMilestone().key());
    assertEquals(RoomUtilityPayer.REPRESENTATIVE_ONLY, dto.payableBy());
    assertTrue(dto.canPay());
    assertFalse(dto.canReport());
    assertEquals(2, dto.memberCount());
    assertEquals(new BigDecimal("125000"), dto.sharePerMember());
  }
}
