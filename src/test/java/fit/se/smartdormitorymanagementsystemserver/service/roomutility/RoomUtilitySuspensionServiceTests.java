package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.ServiceAction;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomServiceState;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Tạm ngưng / không tạm ngưng / khôi phục điện nước do BQL xác nhận. */
class RoomUtilitySuspensionServiceTests extends RoomUtilityTestBase {

  private RoomUtilityBill proposedBill() {
    var b = withMilestones(vn("2026-11-10T23:59"), RoomUtilityPolicy.DEFAULT);
    b.setStatus("OVERDUE");
    escalation.advance("bill", vn("2026-11-16T00:00"));
    assertEquals(RoomServiceState.SUSPENSION_PROPOSED, b.getServiceState());
    return b;
  }

  private void pay(RoomUtilityBill b) {
    var attempt = new RoomUtilityPaymentAttempt();
    attempt.setId("attempt");
    attempt.setBill(EntityReferenceFixtures.reference(RoomUtilityBill.class, b.getId()));
    attempt.setStudent(EntityReferenceFixtures.reference(Student.class, "s2"));
    assertNull(service.settle(attempt, 250000, 1));
  }

  @Test
  void fullCycleSuspendPayRestore() {
    var b = proposedBill();
    loginStaff();
    service.confirmSuspended(new ServiceAction("bill", "Đã ngắt aptomat phòng"));
    assertEquals(RoomServiceState.SUSPENDED, b.getServiceState());
    assertNotNull(b.getServiceSuspendedAt());
    assertEquals("staff", b.serviceActionById());
    assertTrue(sentEvents().contains("ROOM_UTILITY:bill:SERVICE_SUSPENDED"));

    pay(b);
    assertEquals(RoomServiceState.RESTORE_REQUIRED, b.getServiceState());
    assertNotNull(b.getRestoreRequestedAt());
    assertTrue(sentEvents().contains("ROOM_UTILITY:bill:RESTORE_REQUIRED"));

    service.confirmRestored(new ServiceAction("bill", "Đã đóng lại aptomat"));
    assertEquals(RoomServiceState.NORMAL, b.getServiceState());
    assertNotNull(b.getServiceRestoredAt());
    assertTrue(sentEvents().contains("ROOM_UTILITY:bill:SERVICE_RESTORED"));
  }

  @Test
  void payingBeforeSuspensionCancelsProposal() {
    var b = proposedBill();
    pay(b);
    assertEquals(RoomServiceState.NORMAL, b.getServiceState());
    assertTrue(sentEvents().contains("ROOM_UTILITY:bill:SUSPENSION_CANCELLED"));
  }

  @Test
  void staffMaySkipSuspensionWithReason() {
    var b = proposedBill();
    loginStaff();
    service.skipSuspension(new ServiceAction("bill", "Phòng hẹn đóng ngày mai"));
    assertEquals(RoomServiceState.NORMAL, b.getServiceState());
    assertEquals("Phòng hẹn đóng ngày mai", b.getServiceNote());
  }

  @Test
  void actionsRequireMatchingState() {
    var b = proposedBill();
    loginStaff();
    assertThrows(ApiException.class, () -> service.confirmRestored(new ServiceAction("bill", "Khôi phục")));
    service.confirmSuspended(new ServiceAction("bill", "Đã ngắt điện"));
    assertThrows(ApiException.class, () -> service.confirmSuspended(new ServiceAction("bill", "Ngắt lần nữa")));
    assertThrows(ApiException.class, () -> service.skipSuspension(new ServiceAction("bill", "Bỏ qua")));
    assertEquals(RoomServiceState.SUSPENDED, b.getServiceState());
  }

  @Test
  void studentCannotConfirm() {
    proposedBill();
    assertThrows(ApiException.class, () -> service.confirmSuspended(new ServiceAction("bill", "Tự ngắt")));
  }

  @Test
  void payingOneBillWhileAnotherKeepsRoomSuspendedNeedsNoRestore() {
    var b = proposedBill();
    loginStaff();
    service.confirmSuspended(new ServiceAction("bill", "Đã ngắt điện"));
    var older = bill();
    older.setId("older");
    older.setStatus("OVERDUE");
    older.setServiceState(RoomServiceState.SUSPENDED);
    when(bills.findByRoom_IdOrderByPeriodToDesc("room")).thenReturn(List.of(b, older));
    pay(b);
    assertEquals(RoomServiceState.NORMAL, b.getServiceState());
    assertFalse(sentEvents().contains("ROOM_UTILITY:bill:RESTORE_REQUIRED"));
  }

  @Test
  void newViolationWhileRoomAlreadySuspendedIsSuspendedDirectly() {
    var older = bill();
    older.setId("older");
    older.setStatus("OVERDUE");
    older.setServiceState(RoomServiceState.SUSPENDED);
    var b = withMilestones(vn("2026-11-10T23:59"), RoomUtilityPolicy.DEFAULT);
    when(bills.findByRoom_IdOrderByPeriodToDesc("room")).thenReturn(List.of(b, older));
    escalation.advance("bill", vn("2026-11-16T00:00"));
    assertEquals(RoomServiceState.SUSPENDED, b.getServiceState());
    assertFalse(sentEvents().contains("ROOM_UTILITY:bill:SUSPENSION_PROPOSED"));
  }
}
