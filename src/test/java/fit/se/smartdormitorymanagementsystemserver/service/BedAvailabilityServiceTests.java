package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.PlatformTransactionManager;

class BedAvailabilityServiceTests {
    private BedAvailabilityService service;
    private BedRepository beds;

    @BeforeEach
    void setUp() {
        beds = mock(BedRepository.class);
        when(beds.findLocations(anyCollection())).thenAnswer(invocation -> {
            Collection<String> ids = invocation.getArgument(0);
            List<Object[]> rows = new ArrayList<>();
            for (String id : ids) {
                rows.add(new Object[] {id, BedStatus.AVAILABLE, "room-1", "floor-1", "building-1", Gender.MALE,
                        RoomStatus.ACTIVE});
            }
            return rows;
        });
        when(beds.countBedsByRoom(BedStatus.AVAILABLE, RoomStatus.MAINTENANCE))
                .thenReturn(List.<Object[]>of(new Object[] {"room-1", "floor-1", "building-1", Gender.MALE, 2L}));
        service = new BedAvailabilityService(
                beds, mock(SimpMessagingTemplate.class), mock(PlatformTransactionManager.class), 120, 10);
    }

    @AfterEach
    void tearDown() {
        service.shutdown();
    }

    @Test
    void anotherStudentCannotHoldOrBookAHeldBed() {
        service.hold("student-a", "bed-1", false);

        ApiException error = assertThrows(ApiException.class, () -> service.hold("student-b", "bed-1", false));
        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        assertTrue(service.heldByOther("bed-1", "student-b"));
        assertFalse(service.heldByOther("bed-1", "student-a"));
    }

    @Test
    void pickingAnotherBedReleasesThePreviousOne() {
        service.hold("student-a", "bed-1", false);
        service.hold("student-a", "bed-2", false);

        assertFalse(service.heldByOther("bed-1", "student-b"));
        assertTrue(service.heldByOther("bed-2", "student-b"));
        service.release("student-a");
        assertFalse(service.heldByOther("bed-2", "student-b"));
    }

    @Test
    void snapshotSubtractsBedsHeldByOthersButNotMine() {
        service.hold("student-a", "bed-1", false);

        var forOther = service.snapshot("student-b", Gender.MALE);
        assertEquals(List.of("bed-1"), forOther.heldBedIds());
        assertEquals(1L, forOther.rooms().get("room-1"));
        assertEquals(1L, forOther.buildings().get("building-1"));

        var forHolder = service.snapshot("student-a", Gender.MALE);
        assertTrue(forHolder.heldBedIds().isEmpty());
        assertEquals("bed-1", forHolder.myHold().bedId());
        assertEquals(2L, forHolder.rooms().get("room-1"));

        // Tầng nam không tính cho sinh viên nữ: tòa coi như hết chỗ.
        assertFalse(service.snapshot("student-c", Gender.FEMALE).buildings().containsKey("building-1"));
    }

    @Test
    void renewingKeepsTheOriginalTenMinuteDeadline() {
        var first = service.hold("student-a", "bed-1", false);
        var renewed = service.hold("student-a", "bed-1", true);

        assertEquals(first.holdDeadline(), renewed.holdDeadline());
        assertFalse(renewed.expiresAt().isAfter(renewed.holdDeadline()));
    }

    @Test
    void holdLapsesAfterTheMaximumAndCannotBeSilentlyRenewed() {
        BedAvailabilityService noTime = new BedAvailabilityService(
                beds, mock(SimpMessagingTemplate.class), mock(PlatformTransactionManager.class), 120, 0);
        try {
            noTime.hold("student-a", "bed-1", false);

            assertFalse(noTime.heldByOther("bed-1", "student-b"));
            ApiException error = assertThrows(ApiException.class, () -> noTime.hold("student-a", "bed-1", true));
            assertEquals("BED_HOLD_EXPIRED", error.getCode());
            // Sinh viên tự bấm chọn lại thì được giữ lượt mới.
            noTime.hold("student-a", "bed-1", false);
        } finally {
            noTime.shutdown();
        }
    }
}
