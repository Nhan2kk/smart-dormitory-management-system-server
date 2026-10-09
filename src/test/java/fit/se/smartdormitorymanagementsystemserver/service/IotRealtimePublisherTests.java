package fit.se.smartdormitorymanagementsystemserver.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotIncidentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotTelemetryUpdateEvent;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotTelemetryUpdatedRequest;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.simp.SimpMessagingTemplate;

class IotRealtimePublisherTests {
    private final SimpMessagingTemplate messaging = mock(SimpMessagingTemplate.class);
    private final RoomResidentDirectory residents = mock(RoomResidentDirectory.class);
    private final IotRealtimePublisher publisher = new IotRealtimePublisher(messaging, residents);

    private static User student(String username) {
        User user = new User();
        user.setUsername(username);
        return user;
    }

    @Test
    void incidentGoesToStaffTopicAndEveryResidentOfTheRoom() {
        IotIncidentResponse incident = IotIncidentResponse.builder().id("i-1").roomCode("A101").build();
        when(residents.activeResidents("A101")).thenReturn(List.of(student("SV1"), student("SV2")));

        publisher.publishIncident(incident);

        verify(messaging).convertAndSend(IotRealtimePublisher.STAFF_INCIDENTS, incident);
        verify(messaging).convertAndSendToUser("SV1", IotRealtimePublisher.USER_INCIDENTS, incident);
        verify(messaging).convertAndSendToUser("SV2", IotRealtimePublisher.USER_INCIDENTS, incident);
    }

    @Test
    void telemetryUpdateSendsEachStudentOnlyTheirRoom() {
        Instant hour = Instant.parse("2026-10-09T03:00:00Z");
        when(residents.activeResidents(any(java.util.Collection.class)))
                .thenReturn(Map.of("A101", List.of(student("SV1")), "B202", List.of()));

        publisher.publishTelemetryUpdates(List.of(
                new IotTelemetryUpdatedRequest.Room("a101", hour),
                new IotTelemetryUpdatedRequest.Room("B202", hour)));

        ArgumentCaptor<IotTelemetryUpdateEvent> staff = ArgumentCaptor.forClass(IotTelemetryUpdateEvent.class);
        verify(messaging).convertAndSend(eq(IotRealtimePublisher.STAFF_TELEMETRY), staff.capture());
        org.junit.jupiter.api.Assertions.assertEquals(2, staff.getValue().rooms().size());

        ArgumentCaptor<IotTelemetryUpdateEvent> mine = ArgumentCaptor.forClass(IotTelemetryUpdateEvent.class);
        verify(messaging).convertAndSendToUser(eq("SV1"), eq(IotRealtimePublisher.USER_TELEMETRY), mine.capture());
        org.junit.jupiter.api.Assertions.assertEquals(
                List.of(new IotTelemetryUpdatedRequest.Room("A101", hour)), mine.getValue().rooms());
        verify(messaging, never()).convertAndSendToUser(anyString(), eq(IotRealtimePublisher.USER_INCIDENTS), any());
    }
}
