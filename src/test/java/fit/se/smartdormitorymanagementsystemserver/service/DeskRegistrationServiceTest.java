package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.DeskRegistrationDtos.DeskRegistrationRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.DeskRegistrationDtos.DeskRoomOptions;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.DeskRegistrationDtos.DeskRoomSearch;
import fit.se.smartdormitorymanagementsystemserver.enums.BuildingStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignAudience;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Nhân viên đăng ký hộ: chỉ với đợt đã đóng, sinh viên đủ điều kiện và giường đúng giới tính. */
class DeskRegistrationServiceTest {
    private final RegistrationService registrations = mock(RegistrationService.class);
    private final CampaignQuotaPolicy quotas = mock(CampaignQuotaPolicy.class);
    private final DormSettlementService settlement = mock(DormSettlementService.class);
    private final CurrentUserService currentUser = mock(CurrentUserService.class);
    private final StudentRepository students = mock(StudentRepository.class);
    private final RegistrationCampaignRepository campaigns = mock(RegistrationCampaignRepository.class);
    private final SnapshotLocationResolver locations = mock(SnapshotLocationResolver.class);
    private final BedRepository beds = mock(BedRepository.class);
    private final DeskRegistrationService service = new DeskRegistrationService(
            registrations, quotas, settlement, new StudentCohortResolver(), mock(BedAvailabilityService.class),
            mock(TermBedPolicy.class), currentUser, locations, students, campaigns,
            mock(RegistrationRepository.class), beds);

    private final Student student = new Student();
    private final RegistrationCampaign campaign = new RegistrationCampaign();

    @BeforeEach
    void setUp() {
        student.setId("s1");
        student.setStudentCode("22001");
        student.setGender("male");
        student.setActive(true);
        when(students.findByStudentCodeIgnoreCase("22001")).thenReturn(Optional.of(student));

        campaign.setId("c1");
        campaign.setRegistrationStart(OffsetDateTime.now().minusDays(30));
        campaign.setRegistrationEnd(OffsetDateTime.now().minusDays(1));
        campaign.setStayStartDate(RegistrationService.today().minusDays(10));
        campaign.setStayEndDate(RegistrationService.today().plusMonths(3));
        when(campaigns.findById("c1")).thenReturn(Optional.of(campaign));
        when(registrations.lockForRegistration("c1", student)).thenReturn(campaign);
    }

    private static Bed bed(String id, Gender floorGender) {
        Building building = new Building();
        building.setId("b1");
        building.setStatus(BuildingStatus.ACTIVE);
        Floor floor = new Floor();
        floor.setBuilding(building);
        floor.setGender(floorGender);
        Room room = new Room();
        room.setId("room-" + id);
        room.setFloor(floor);
        room.setPrice(BigDecimal.valueOf(1_000_000));
        Bed bed = new Bed();
        bed.setId(id);
        bed.setRoom(room);
        return bed;
    }

    @Test
    void openCampaignIsRejected() {
        campaign.setRegistrationEnd(OffsetDateTime.now().plusDays(1));
        ApiException error = assertThrows(ApiException.class,
                () -> service.register(new DeskRegistrationRequest("22001", "c1", "bed1")));
        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        verify(registrations, never()).reserve(any(), any(), any(), any(), any());
    }

    @Test
    void endedTermIsRejected() {
        campaign.setStayEndDate(RegistrationService.today());
        assertThrows(ApiException.class, () -> service.findRooms(new DeskRoomSearch("22001", "c1")));
    }

    @Test
    void unknownStudentIsNotFound() {
        ApiException error = assertThrows(ApiException.class,
                () -> service.findRooms(new DeskRoomSearch("99999", "c1")));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatus());
    }

    @Test
    void studentWithDebtCannotBeRegistered() {
        doThrow(new ApiException(HttpStatus.CONFLICT, "Còn công nợ"))
                .when(settlement).requireClearedForRegistration(student);
        assertThrows(ApiException.class,
                () -> service.register(new DeskRegistrationRequest("22001", "c1", "bed1")));
        verify(registrations, never()).reserve(any(), any(), any(), any(), any());
    }

    @Test
    void onlyBedsMatchingGenderAreOffered() {
        when(beds.findSelectableBeds(any(), any(), any(), any()))
                .thenReturn(List.of(bed("male", Gender.MALE), bed("female", Gender.FEMALE), bed("any", null)));
        DeskRoomOptions options = service.findRooms(new DeskRoomSearch(" 22001 ", "c1"));
        assertEquals(List.of("room-male", "room-any"), options.rooms().stream().map(room -> room.id()).toList());
        assertEquals("22001", options.student().studentCode());
    }

    @Test
    void registrationNotifiesStudentAndAuditsStaff() {
        User staff = new User();
        when(currentUser.requireCurrentUser()).thenReturn(staff);
        RegistrationCampaignAudience audience = new RegistrationCampaignAudience();
        when(registrations.requireAudience(eq(campaign), any())).thenReturn(audience);
        Bed bed = bed("bed1", null);
        when(beds.findByIdForUpdate("bed1")).thenReturn(Optional.of(bed));
        Registration saved = new Registration();
        saved.setPaymentDeadline(OffsetDateTime.now().plusDays(1));
        saved.setBed(bed);
        when(locations.building(any())).thenReturn(bed.getRoom().getBuilding());
        when(locations.floor(any())).thenReturn(bed.getRoom().getFloor());
        when(registrations.reserve(student, campaign, audience, bed, null)).thenReturn(saved);

        var response = service.register(new DeskRegistrationRequest("22001", "c1", "bed1"));

        assertEquals("pending_payment", response.status());
        verify(registrations).notifyStudent(
                eq(saved), eq("SUBMITTED"), eq("Ban quản lý đã đăng ký KTX cho bạn"), any(), eq(NotifyKind.INFO));
        verify(registrations).auditCreated(saved, staff);
        verify(quotas).makeRoom(campaign, audience, bed.getRoom().getBuilding());
    }
}
