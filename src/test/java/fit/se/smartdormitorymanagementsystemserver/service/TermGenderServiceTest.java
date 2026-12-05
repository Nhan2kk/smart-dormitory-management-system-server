package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.StayTerm;
import fit.se.smartdormitorymanagementsystemserver.models.StayTermFloorGender;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StayTermFloorGenderRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StayTermRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Phân khu giới tính theo kỳ lưu trú: tra giới tính theo kỳ, đặt cho kỳ sau, áp khi kỳ bắt đầu. */
class TermGenderServiceTest {
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final StayTermFloorGenderRepository overrides = mock(StayTermFloorGenderRepository.class);
    private final StayTermRepository terms = mock(StayTermRepository.class);
    private final FloorRepository floors = mock(FloorRepository.class);
    private final BuildingRepository buildings = mock(BuildingRepository.class);
    private final RegistrationRepository registrations = mock(RegistrationRepository.class);
    private final StudentCohortResolver cohortResolver = mock(StudentCohortResolver.class);
    private final RegistrationCampaignRepository campaigns = mock(RegistrationCampaignRepository.class);
    private final TermGenderService service = new TermGenderService(
            overrides, terms, floors, buildings, registrations, cohortResolver, campaigns);

    private Building building;
    private Floor floor1;
    private Floor floor2;
    private StayTerm nextTerm;

    @BeforeEach
    void setUp() {
        building = new Building();
        building.setId("b1");
        building.setName("Tòa A");
        building.setGender(Gender.MALE);
        floor1 = floor("f1", "Tầng 1", Gender.MALE);
        floor2 = floor("f2", "Tầng 2", Gender.MALE);
        nextTerm = term("t2", TODAY.plusDays(30));
        when(terms.findById("t2")).thenReturn(Optional.of(nextTerm));
        when(buildings.findById("b1")).thenReturn(Optional.of(building));
        when(floors.findByBuildingId("b1")).thenReturn(List.of(floor1, floor2));
    }

    @Test
    void upcomingTermUsesOverrideAndFallsBackToDefault() {
        when(overrides.findByTermId("t2")).thenReturn(List.of(override(nextTerm, floor1, Gender.FEMALE)));

        TermGenders genders = service.forTerm(nextTerm);

        assertEquals(Gender.FEMALE, genders.of(floor1));
        assertEquals(Gender.MALE, genders.of(floor2));
        assertTrue(genders.hasOverrides());
    }

    @Test
    void noneOverrideMeansNoZoningInThatTerm() {
        when(overrides.findByTermId("t2")).thenReturn(List.of(override(nextTerm, floor1, null)));

        assertNull(service.forTerm(nextTerm).of(floor1));
    }

    @Test
    void startedTermUsesCurrentFloorGender() {
        StayTerm current = term("t1", TODAY.minusDays(10));

        assertSame(TermGenders.NONE, service.forTerm(current));
        assertSame(TermGenders.NONE, service.forCampaign(null));
        verify(overrides, never()).findByTermId("t1");
    }

    @Test
    void campaignUsesItsTermGenders() {
        RegistrationCampaign campaign = new RegistrationCampaign();
        campaign.setStayTerm(nextTerm);
        when(overrides.findByTermId("t2")).thenReturn(List.of(override(nextTerm, floor2, Gender.FEMALE)));

        assertEquals(Gender.FEMALE, service.forCampaign(campaign).of(floor2));
    }

    @Test
    void updateForUpcomingTermIgnoresCurrentResidents() {
        when(overrides.findByTermIdAndBuildingId("t2", "b1")).thenReturn(List.of());
        when(registrations.findInTermOnFloors(eq("t2"), anyCollection(), anyCollection())).thenReturn(List.of());

        service.update("t2", "b1", Map.of("f1", "female", "f2", "female"), "admin");

        verify(overrides, org.mockito.Mockito.times(2)).save(any(StayTermFloorGender.class));
        // Giới tính hiện tại của tầng không đổi cho tới khi kỳ bắt đầu.
        assertEquals(Gender.MALE, floor1.getGender());
        verify(floors, never()).save(any());
    }

    @Test
    void updateBlockedWhenTermAlreadyHasOtherGenderRegistrations() {
        when(overrides.findByTermIdAndBuildingId("t2", "b1")).thenReturn(List.of());
        Registration registration = registrationOn(floor1, Gender.MALE);
        when(registrations.findInTermOnFloors(eq("t2"), anyCollection(), anyCollection()))
                .thenReturn(List.of(registration));

        ApiException error = assertThrows(ApiException.class,
                () -> service.update("t2", "b1", Map.of("f1", "female"), "admin"));

        assertTrue(error.getMessage().contains("Tầng 1"));
        verify(overrides, never()).save(any());
    }

    @Test
    void updateRejectedForStartedTerm() {
        StayTerm current = term("t1", TODAY);
        when(terms.findById("t1")).thenReturn(Optional.of(current));

        assertThrows(ApiException.class, () -> service.update("t1", "b1", Map.of("f1", "female"), "admin"));
    }

    @Test
    void defaultChangeBlockedByUpcomingRegistrationsFollowingDefault() {
        when(overrides.findUpcomingByFloorId(eq("f1"), any())).thenReturn(List.of());
        Registration registration = registrationOn(floor1, Gender.MALE);
        RegistrationCampaign campaign = new RegistrationCampaign();
        campaign.setStayTerm(nextTerm);
        registration.setCampaign(campaign);
        when(registrations.findInUpcomingTermsOnFloor(eq("f1"), any(), anyCollection()))
                .thenReturn(List.of(registration));

        assertEquals(List.of(nextTerm.getName()), service.upcomingConflicts(floor1, Gender.FEMALE));

        // Kỳ đã đặt giới tính riêng cho tầng: đổi mặc định không ảnh hưởng kỳ đó.
        when(overrides.findUpcomingByFloorId(eq("f1"), any()))
                .thenReturn(List.of(override(nextTerm, floor1, Gender.MALE)));
        assertTrue(service.upcomingConflicts(floor1, Gender.FEMALE).isEmpty());
    }

    @Test
    void startedTermGendersBecomeCurrentAndSyncBuilding() {
        StayTermFloorGender row1 = override(nextTerm, floor1, Gender.FEMALE);
        StayTermFloorGender row2 = override(nextTerm, floor2, Gender.FEMALE);
        when(overrides.findDueToApply(TODAY)).thenReturn(List.of(row1, row2));

        int changed = service.applyStartedTerms(TODAY);

        assertEquals(2, changed);
        assertEquals(Gender.FEMALE, floor1.getGender());
        assertEquals(Gender.FEMALE, floor2.getGender());
        assertEquals(Gender.FEMALE, building.getGender());
        assertTrue(row1.getAppliedAt() != null && row2.getAppliedAt() != null);
    }

    private Floor floor(String id, String name, Gender gender) {
        Floor floor = new Floor();
        floor.setId(id);
        floor.setName(name);
        floor.setGender(gender);
        floor.setBuilding(building);
        return floor;
    }

    private static StayTerm term(String id, LocalDate start) {
        StayTerm term = new StayTerm();
        term.setId(id);
        term.setCode("KLT-" + id);
        term.setName("Kỳ " + id);
        term.setStartDate(start);
        term.setEndDate(start.plusMonths(5));
        return term;
    }

    private static StayTermFloorGender override(StayTerm term, Floor floor, Gender gender) {
        StayTermFloorGender row = new StayTermFloorGender();
        row.setStayTerm(term);
        row.setFloor(floor);
        row.setGender(gender);
        return row;
    }

    private Registration registrationOn(Floor floor, Gender studentGender) {
        Room room = new Room();
        room.setFloor(floor);
        Bed bed = new Bed();
        bed.setRoom(room);
        Student student = new Student();
        Registration registration = new Registration();
        registration.setBed(bed);
        registration.setStudent(student);
        when(cohortResolver.genderOf(student)).thenReturn(studentGender);
        return registration;
    }
}
