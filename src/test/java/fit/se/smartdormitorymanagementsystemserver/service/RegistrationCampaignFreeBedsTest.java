package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.CampaignFreeBedsResponse.BuildingFreeBeds;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignAudienceRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignBuildingQuotaRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignSaveRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.BuildingStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignScopeType;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.StayTerm;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignAudienceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignBuildingQuotaRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Chỉ tiêu của đợt không được vượt số giường còn trống cho kỳ, cả tổng lẫn từng tòa. */
class RegistrationCampaignFreeBedsTest {
    private static final LocalDate TERM_START = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(40);

    private final RegistrationCampaignRepository campaigns = mock(RegistrationCampaignRepository.class);
    private final RegistrationCampaignAudienceRepository audiences =
            mock(RegistrationCampaignAudienceRepository.class);
    private final RegistrationCampaignBuildingQuotaRepository quotas =
            mock(RegistrationCampaignBuildingQuotaRepository.class);
    private final RegistrationRepository registrations = mock(RegistrationRepository.class);
    private final BuildingRepository buildings = mock(BuildingRepository.class);
    private final BedRepository beds = mock(BedRepository.class);
    private final CurrentUserService currentUser = mock(CurrentUserService.class);
    private final StayTermService terms = mock(StayTermService.class);
    private final RegistrationCampaignService service = new RegistrationCampaignService(
            campaigns, audiences, quotas, registrations, buildings, mock(FloorRepository.class), beds, currentUser,
            mock(AuditLogService.class), mock(StudentCohortResolver.class), terms, mock(TermGenderService.class),
            new TermBedPolicy(registrations));

    /** Tòa A: 3 giường Trống + 1 giường có người hết hạn trước kỳ; tòa B: 2 giường Trống; tòa C ngừng hoạt động. */
    @BeforeEach
    void setUp() {
        Building a = building("a", "Tòa A", BuildingStatus.ACTIVE);
        Building b = building("b", "Tòa B", BuildingStatus.ACTIVE);
        Building c = building("c", "Tòa C", BuildingStatus.INACTIVE);
        when(buildings.findAll()).thenReturn(List.of(b, a, c));
        when(buildings.findAllById(any())).thenAnswer(call -> {
            Iterable<String> ids = call.getArgument(0);
            return List.of(a, b, c).stream()
                    .filter(item -> ((Collection<?>) ids).contains(item.getId())).toList();
        });
        when(beds.countBedsByFloorInBuildings(eq(BedStatus.AVAILABLE), eq(RoomStatus.MAINTENANCE), anyCollection()))
                .thenAnswer(call -> {
                    Collection<String> ids = call.getArgument(2);
                    return List.of(
                                    new Object[] {"a", "a1", 2L}, new Object[] {"a", "a2", 1L},
                                    new Object[] {"b", "b1", 2L}, new Object[] {"c", "c1", 50L}).stream()
                            .filter(row -> ids.contains((String) row[0])).toList();
                });
        when(beds.findLocations(anyCollection())).thenAnswer(call -> ((Collection<String>) call.getArgument(0))
                .stream().map(id -> new Object[] {id, BedStatus.OCCUPIED, "r", "a1", "a", null, RoomStatus.ACTIVE})
                .toList());
        Registration leaving = registration("leaving", TERM_START.minusDays(1));
        Registration staying = registration("staying", TERM_START.plusMonths(3));
        when(registrations.findByStatusIn(any())).thenReturn(List.of(leaving, staying));

        StayTerm term = new StayTerm();
        term.setId("t");
        term.setName("Học kỳ 2");
        term.setStartDate(TERM_START);
        term.setEndDate(TERM_START.plusMonths(5));
        when(terms.findOrThrow("t")).thenReturn(term);
        when(currentUser.getCurrentUser()).thenReturn(new User());
        when(campaigns.saveAndFlush(any())).thenAnswer(call -> {
            RegistrationCampaign campaign = call.getArgument(0);
            campaign.setId("new");
            return campaign;
        });
    }

    @Test
    void countsFreeBedsAndBedsVacatedBeforeTheStay() {
        assertEquals(
                List.of(new BuildingFreeBeds("a", "Tòa A", 4), new BuildingFreeBeds("b", "Tòa B", 2)),
                service.freeBeds(TERM_START).buildings());
    }

    @Test
    void withoutStayDateCountsOnlyBedsFreeNow() {
        assertEquals(
                List.of(new BuildingFreeBeds("a", "Tòa A", 3), new BuildingFreeBeds("b", "Tòa B", 2)),
                service.freeBeds(null).buildings());
    }

    @Test
    void wholeDormitoryQuotaUpToFreeBeds() {
        assertEquals(6, service.create(request(6)).totalQuota());

        ApiException error = assertThrows(ApiException.class, () -> service.create(request(7)));
        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("số giường còn trống của KTX (6)"), error.getMessage());
    }

    @Test
    void buildingQuotaUpToFreeBedsOfThatBuilding() {
        assertEquals(6, service.create(request(6, quota("a", 4), quota("b", 2))).totalQuota());

        ApiException error = assertThrows(
                ApiException.class, () -> service.create(request(5, quota("a", 3), quota("b", 3))));
        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("Tòa B (3) vượt quá số giường còn trống của tòa (2)"),
                error.getMessage());
    }

    @Test
    void updateIsLimitedToo() {
        RegistrationCampaign campaign = new RegistrationCampaign();
        campaign.setId("old");
        campaign.setName("Đợt cũ");
        campaign.setVersion(1L);
        campaign.setRegistrationStart(OffsetDateTime.now().plusDays(1));
        campaign.setRegistrationEnd(OffsetDateTime.now().plusDays(10));
        when(campaigns.findByIdForUpdate("old")).thenReturn(Optional.of(campaign));

        assertThrows(ApiException.class, () -> service.update("old", request(7)));
        assertEquals(6, service.update("old", request(6)).totalQuota());
    }

    private static RegistrationCampaignBuildingQuotaRequest quota(String buildingId, int quota) {
        return new RegistrationCampaignBuildingQuotaRequest(buildingId, quota);
    }

    private static RegistrationCampaignSaveRequest request(
            int totalQuota, RegistrationCampaignBuildingQuotaRequest... buildingQuotas) {
        OffsetDateTime start = OffsetDateTime.now().plusDays(1);
        OffsetDateTime end = start.plusDays(10);
        return new RegistrationCampaignSaveRequest("Đợt", start, end, null, totalQuota,
                buildingQuotas.length == 0
                        ? RegistrationCampaignScopeType.ALL_BUILDINGS : RegistrationCampaignScopeType.SELECTED_BUILDINGS,
                null, List.of(new RegistrationCampaignAudienceRequest("ALL", start, end, null, null, 1)),
                null, 1L, Arrays.asList(buildingQuotas), TERM_START, null, "t");
    }

    private static Building building(String id, String name, BuildingStatus status) {
        Building building = new Building();
        building.setId(id);
        building.setName(name);
        building.setStatus(status);
        return building;
    }

    /** Đơn đang giữ một giường có người, hết hạn ở ngày {@code end}. */
    private static Registration registration(String bedId, LocalDate end) {
        Room room = new Room();
        room.setStatus(RoomStatus.ACTIVE);
        Bed bed = new Bed();
        bed.setId(bedId);
        bed.setStatus(BedStatus.OCCUPIED);
        bed.setRoom(room);
        RegistrationCampaign campaign = new RegistrationCampaign();
        campaign.setId("previous");
        Registration registration = new Registration();
        registration.setBed(bed);
        registration.setCampaign(campaign);
        registration.setStayEndDate(end);
        registration.setTotalMonths(BigDecimal.valueOf(5));
        return registration;
    }
}
