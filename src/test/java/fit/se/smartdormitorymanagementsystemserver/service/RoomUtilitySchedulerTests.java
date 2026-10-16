package fit.se.smartdormitorymanagementsystemserver.service;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class RoomUtilitySchedulerTests {
  @Test
  void failedClosingDoesNotStopOtherRoomsOrReminderDelivery() {
    var service = mock(RoomUtilityService.class);
    var rooms = mock(RoomRepository.class);
    var bills = mock(RoomUtilityBillRepository.class);
    var outbox = mock(RoomUtilityNotificationRepository.class);
    var delivery = mock(RoomUtilityNotificationService.class);
    var escalation =
        mock(
            fit.se.smartdormitorymanagementsystemserver.service.roomutility
                .RoomUtilityEscalationService.class);
    var scheduler = new RoomUtilityScheduler(service, rooms, bills, outbox, delivery, escalation);
    var first = new Room();
    first.setId("first");
    var second = new Room();
    second.setId("second");
    when(rooms.findAll()).thenReturn(List.of(first, second));
    doThrow(new IllegalStateException("IoT unavailable")).when(service).automaticIssue("first");
    scheduler.scanClosing();
    verify(service).automaticIssue("second");
    verify(service).issueFailed("first", "IoT unavailable");
    var bill = new RoomUtilityBill();
    bill.setId("bill");
    when(bills.findByStatusInOrderByDueAtAsc(any())).thenReturn(List.of(bill));
    scheduler.scanReminders();
    verify(escalation).advance(eq("bill"), any());
    var event = new RoomUtilityNotification();
    event.setId("event");
    when(outbox.findTop100ByDeliveredAtIsNullOrderByCreatedAtAsc()).thenReturn(List.of(event));
    scheduler.deliverNotifications();
    verify(delivery).deliver("event");
  }
}
