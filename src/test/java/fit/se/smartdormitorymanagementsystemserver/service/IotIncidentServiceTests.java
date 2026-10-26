package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotIncidentIngestRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentType;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.IotIncident;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.IotDeviceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.IotIncidentRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.NotifyRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.ResidencyRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class IotIncidentServiceTests {
    private final IotIncidentRepository incidentRepository = mock(IotIncidentRepository.class);
    private final IotDeviceRepository deviceRepository = mock(IotDeviceRepository.class);
    private final RoomRepository roomRepository = mock(RoomRepository.class);
    private final ResidencyRecordRepository residencyRepository = mock(ResidencyRecordRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final NotifyService notifyService = mock(NotifyService.class);
    private IotIncidentService service;

    @BeforeEach
    void setUp() {
        service = new IotIncidentService(EntityReferenceFixtures.resolver(),
                incidentRepository,
                mock(NotifyRepository.class),
                mock(CurrentUserService.class),
                mock(PlatformTransactionManager.class),
                deviceRepository,
                roomRepository,
                residencyRepository,
                userRepository,
                notifyService,
                mock(IotRealtimePublisher.class));
        Room room = new Room();
        room.setId("room-b205");
        room.setCode("B205");
        when(roomRepository.findByCodeIgnoreCase("B205")).thenReturn(Optional.of(room));
        when(deviceRepository.findByDeviceId(anyString())).thenReturn(Optional.empty());
        when(incidentRepository.findByEventId(anyString())).thenReturn(Optional.empty());
        when(incidentRepository.save(any(IotIncident.class))).thenAnswer(invocation -> {
            IotIncident incident = invocation.getArgument(0);
            if (incident.getId() == null) incident.setId("incident-1");
            when(incidentRepository.findById(incident.getId())).thenReturn(Optional.of(incident));
            return incident;
        });
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    private static void commit() {
        List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
        TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationManager.initSynchronization();
        synchronizations.forEach(TransactionSynchronization::afterCommit);
    }

    private static IotIncidentIngestRequest request(String eventId) {
        IotIncidentIngestRequest request = new IotIncidentIngestRequest();
        request.setEventId(eventId);
        request.setDeviceId("SIM_B205");
        request.setRoomCode("B205");
        request.setDataSource("SIMULATED");
        request.setType(IotIncidentType.WATER_ABNORMAL_HIGH);
        request.setSeverity(IotIncidentSeverity.WARNING);
        request.setRiskScore(0.8);
        request.setDetectedAt(OffsetDateTime.now());
        request.setReadingIds(List.of(eventId + "-reading"));
        request.setReasons(List.of("Nước 24h qua gấp 3 lần mức nền"));
        return request;
    }

    private static User user(String id, UserRole role) {
        User user = new User();
        user.setId(id);
        user.setUsername(id);
        user.setRole(role);
        return user;
    }

    @Test
    void studentsInTheRoomAreNotifiedForEveryIncident() {
        when(incidentRepository.findByRoomCodeAndStatusIn(eq("B205"), anyList())).thenReturn(List.of());
        when(userRepository.findByRoleInAndActiveTrue(anyList())).thenReturn(List.of(user("admin", UserRole.ADMIN)));
        when(residencyRepository.findActiveStudentIdsByRoomCode("B205")).thenReturn(List.of("student-1"));
        when(userRepository.findByIdInAndActiveTrue(List.of("student-1")))
                .thenReturn(List.of(user("student-1", UserRole.STUDENT)));

        service.ingestIncident(request("EVT-1"));
        commit();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<User>> recipients = ArgumentCaptor.forClass(List.class);
        verify(notifyService).createSystemNotify(eq("EVT-1"), anyString(), anyString(), any(), any(),
                eq("/student/iot-incidents/incident-1"), anyBoolean(), recipients.capture());
        assertEquals("student-1", recipients.getValue().get(0).getId());
    }

    @Test
    void repeatedDetectionMergesIntoOpenIncidentWithoutNotifyingAgain() {
        IotIncident ongoing = IotIncident.builder()
                .id("incident-open")
                .eventId("EVT-1")
                .roomCode("B205")
                .type(IotIncidentType.WATER_ABNORMAL_HIGH)
                .severity(IotIncidentSeverity.WARNING)
                .status(IotIncidentStatus.OPEN)
                .riskScore(0.8)
                .readingIdsJson("[\"EVT-1-reading\"]")
                .notificationStatus("SENT")
                .build();
        when(incidentRepository.findByRoomCodeAndStatusIn(eq("B205"), anyList())).thenReturn(List.of(ongoing));

        var response = service.ingestIncident(request("EVT-2"));
        commit();

        assertEquals("incident-open", response.getId());
        assertEquals(2, ongoing.getOccurrenceCount());
        verify(incidentRepository, times(1)).save(any(IotIncident.class));
        verify(notifyService, never()).createSystemNotify(anyString(), anyString(), anyString(), any(), any(),
                anyString(), anyBoolean(), anyList());
    }
}
