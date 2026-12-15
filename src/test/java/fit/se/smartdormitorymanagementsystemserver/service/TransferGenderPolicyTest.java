package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferApproveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomTransferStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferRequest;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.AssetRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomCheckoutRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTransferAssetEvaluationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTransferRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

/** Chuyển phòng theo phân khu nam/nữ: quy tắc và việc chặn ở bước gửi, bước duyệt. */
class TransferGenderPolicyTest {
    private static final String NO_RESIDENCY = "Sinh viên chưa có nơi ở hiện tại để yêu cầu chuyển phòng";

    private final FloorRepository floors = mock(FloorRepository.class);
    private final TransferGenderPolicy policy = new TransferGenderPolicy(new StudentCohortResolver(), floors);

    private final RoomTransferRequestRepository requests = mock(RoomTransferRequestRepository.class);
    private final CurrentUserService currentUser = mock(CurrentUserService.class);
    private final ResidencyRecordService residency = mock(ResidencyRecordService.class);
    private final BuildingRepository buildings = mock(BuildingRepository.class);
    private final RoomRepository rooms = mock(RoomRepository.class);
    private final BedRepository beds = mock(BedRepository.class);
    private final BillService bills = mock(BillService.class);
    private final RoomTransferRequestService service = new RoomTransferRequestService(
            mock(SnapshotLocationResolver.class), mock(EntityReferenceResolver.class), requests,
            mock(RoomTransferAssetEvaluationRepository.class), currentUser, residency, mock(AttachmentService.class),
            buildings, floors, rooms, beds, mock(StudentRepository.class), mock(AssetRepository.class),
            mock(AssetService.class), bills, mock(CheckInRecordRepository.class), mock(CheckInRecordFactory.class),
            mock(StayBasisResolver.class), mock(AssetChecklistBuilder.class), mock(RefundProofSupport.class),
            mock(RoomCheckoutRequestRepository.class), mock(BusinessNotifier.class),
            mock(RefundRecordingSupport.class), 3);

    private final Building building = new Building();
    private final Floor floor = new Floor();
    private final Room room = new Room();
    private final Bed bed = new Bed();

    @BeforeEach
    void setUp() {
        building.setId("b");
        building.setName("Tòa B");
        floor.setId("f");
        floor.setName("Tầng 2");
        floor.setBuilding(building);
        room.setId("r");
        room.setCode("B203");
        room.setFloor(floor);
        bed.setId("bed");
        bed.setRoom(room);
        bed.setStatus(BedStatus.AVAILABLE);
        when(buildings.findById("b")).thenReturn(Optional.of(building));
        when(floors.findById("f")).thenReturn(Optional.of(floor));
        when(rooms.findById("r")).thenReturn(Optional.of(room));
        when(beds.findById("bed")).thenReturn(Optional.of(bed));
        when(residency.findCurrent(anyString())).thenReturn(Optional.empty());
        ReflectionTestUtils.setField(service, "genderPolicy", policy);
        ReflectionTestUtils.setField(service, "roomUtilities", mock(RoomUtilityService.class));
        ReflectionTestUtils.setField(service, "departureChecks", mock(DepartureCheckService.class));
    }

    @ParameterizedTest
    @CsvSource({"male,MALE", "Nam,MALE", "female,FEMALE", "Nữ,FEMALE", "male,", "female,", ","})
    void allowsMatchingOrUnzonedFloor(String studentGender, Gender floorGender) {
        floor.setGender(floorGender);

        assertDoesNotThrow(() -> policy.requireForSubmit(student(studentGender), room));
        assertDoesNotThrow(() -> policy.requireForApproval(student(studentGender), room));
    }

    @ParameterizedTest
    @CsvSource({"male,FEMALE,nữ", "female,MALE,nam"})
    void rejectsFloorOfTheOtherGender(String studentGender, Gender floorGender, String label) {
        floor.setGender(floorGender);

        ApiException error = assertThrows(ApiException.class,
                () -> policy.requireForSubmit(student(studentGender), room));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        assertEquals("GENDER_MISMATCH", error.getCode());
        assertEquals("Tầng 2 của Tòa B chỉ dành cho sinh viên " + label, error.getMessage());
    }

    @Test
    void zonedFloorNeedsStudentGender() {
        floor.setGender(Gender.MALE);

        ApiException error = assertThrows(ApiException.class, () -> policy.requireForSubmit(student(null), room));

        assertEquals("GENDER_MISSING", error.getCode());
    }

    @Test
    void listingWithoutGenderFailsOnlyWhenEveryFloorIsZoned() {
        assertEquals(Gender.FEMALE, policy.listingGender(student("female")));

        when(floors.existsByGenderIsNull()).thenReturn(true);
        assertNull(policy.listingGender(student(null)));

        when(floors.existsByGenderIsNull()).thenReturn(false);
        ApiException error = assertThrows(ApiException.class, () -> policy.listingGender(student(null)));
        assertEquals("GENDER_MISSING", error.getCode());
    }

    /** Gọi thẳng API tạo yêu cầu với phòng sai giới tính (không qua danh sách đã lọc). */
    @ParameterizedTest
    @CsvSource({"male,FEMALE,GENDER_MISMATCH", "female,MALE,GENDER_MISMATCH", ",MALE,GENDER_MISSING"})
    void createRejectsRoomOfTheOtherGender(String studentGender, Gender floorGender, String code) {
        floor.setGender(floorGender);
        Student current = student(studentGender);
        when(currentUser.getCurrentStudent()).thenReturn(current);

        ApiException error = assertThrows(ApiException.class, () -> service.create(createRequest()));

        assertEquals(code, error.getCode());
        verify(requests, never()).save(any());
    }

    @ParameterizedTest
    @CsvSource({"male,MALE", "female,FEMALE", "male,"})
    void createPassesGenderCheckForSuitableRoom(String studentGender, Gender floorGender) {
        floor.setGender(floorGender);
        Student current = student(studentGender);
        when(currentUser.getCurrentStudent()).thenReturn(current);

        // Qua được bước giới tính thì dừng ở bước kế tiếp (sinh viên thử nghiệm chưa có nơi ở).
        ApiException error = assertThrows(ApiException.class, () -> service.create(createRequest()));

        assertEquals(NO_RESIDENCY, error.getMessage());
    }

    @Test
    void approveRejectsWhenFloorWasRezonedAfterSubmit() {
        floor.setGender(Gender.FEMALE);
        Room oldRoom = new Room();
        oldRoom.setId("old");
        oldRoom.setFloor(floor);
        Bed oldBed = new Bed();
        oldBed.setRoom(oldRoom);
        RoomTransferRequest request = new RoomTransferRequest();
        request.setId("req");
        request.setStudent(student("male"));
        request.setCurrentBed(oldBed);
        request.setDesiredBed(bed);
        request.setStatus(RoomTransferStatus.INSPECTED);
        when(requests.findById("req")).thenReturn(Optional.of(request));

        ApiException error = assertThrows(ApiException.class,
                () -> service.approve("req", (RoomTransferApproveRequest) null));

        assertEquals("GENDER_MISMATCH", error.getCode());
        assertEquals(RoomTransferStatus.INSPECTED, request.getStatus());
        assertEquals(BedStatus.AVAILABLE, bed.getStatus());
        verify(requests, never()).save(any());
        verify(bills, never()).createFromRoomTransferSettlement(any(), any(), any(), any(), any(), any());
    }

    private static Student student(String gender) {
        Student student = new Student();
        student.setId("s");
        student.setGender(gender);
        return student;
    }

    private static RoomTransferRequestCreateRequest createRequest() {
        return new RoomTransferRequestCreateRequest(
                "b", "f", "r", "bed", "Muốn chuyển phòng", null, null, LocalDate.now().plusDays(1));
    }
}
