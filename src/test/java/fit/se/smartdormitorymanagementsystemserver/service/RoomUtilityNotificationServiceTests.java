package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.util.*;
import org.junit.jupiter.api.Test;

class RoomUtilityNotificationServiceTests {
  @Test
  void paidBillSuppressesQueuedReminder() {
    var outbox = mock(RoomUtilityNotificationRepository.class);
    var bills = mock(RoomUtilityBillRepository.class);
    var users = mock(UserRepository.class);
    var notify = mock(NotifyService.class);
    var service = new RoomUtilityNotificationService(outbox, bills, users, notify);
    var n = new RoomUtilityNotification();
    n.setId("event");
    n.setBill(EntityReferenceFixtures.reference(RoomUtilityBill.class, "bill"));
    n.setReminder(true);
    when(outbox.findLockedById("event")).thenReturn(Optional.of(n));
    var b = new RoomUtilityBill();
    b.setStatus("PAID");
    when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    service.deliver("event");
    assertNotNull(n.getDeliveredAt());
    verifyNoInteractions(notify);
  }

  @Test
  void deliveryFailureRemainsPendingForRetry() {
    var outbox = mock(RoomUtilityNotificationRepository.class);
    var bills = mock(RoomUtilityBillRepository.class);
    var users = mock(UserRepository.class);
    var notify = mock(NotifyService.class);
    var service = new RoomUtilityNotificationService(outbox, bills, users, notify);
    var n = new RoomUtilityNotification();
    n.setId("event");
    n.setRecipientIds("s1");
    when(outbox.findLockedById("event")).thenReturn(Optional.of(n));
    when(notify.createSystemNotify(
            anyString(), any(), any(), any(), any(), any(), anyBoolean(), any()))
        .thenThrow(new IllegalStateException("offline"));
    assertThrows(IllegalStateException.class, () -> service.deliver("event"));
    assertNull(n.getDeliveredAt());
  }
}
