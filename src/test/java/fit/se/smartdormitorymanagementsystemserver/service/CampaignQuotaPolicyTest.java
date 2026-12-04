package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignAudience;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignBuildingQuota;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignBuildingQuotaRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Hết chỉ tiêu: sinh viên tự đăng ký bị chặn, nhân viên đăng ký hộ thì chỉ tiêu được nâng thêm một suất. */
class CampaignQuotaPolicyTest {
    private final RegistrationRepository registrations = mock(RegistrationRepository.class);
    private final RegistrationCampaignBuildingQuotaRepository buildingQuotas =
            mock(RegistrationCampaignBuildingQuotaRepository.class);
    private final CampaignQuotaPolicy policy = new CampaignQuotaPolicy(registrations, buildingQuotas);

    private final RegistrationCampaign campaign = new RegistrationCampaign();
    private final RegistrationCampaignAudience audience = new RegistrationCampaignAudience();
    private final RegistrationCampaignBuildingQuota buildingQuota = new RegistrationCampaignBuildingQuota();
    private final Building building = new Building();

    @BeforeEach
    void setUp() {
        campaign.setId("c1");
        campaign.setTotalQuota(80);
        audience.setAudienceCode("2026-2027");
        audience.setQuota(50);
        building.setId("b1");
        buildingQuota.setQuota(40);
        when(buildingQuotas.findByCampaign_IdAndBuildingId("c1", "b1")).thenReturn(Optional.of(buildingQuota));
    }

    private void used(long total, long cohort, long inBuilding) {
        when(registrations.countByCampaign_IdAndStatusIn(eq("c1"), any())).thenReturn(total);
        when(registrations.countByCampaign_IdAndCohortAndStatusIn(eq("c1"), eq("2026-2027"), any()))
                .thenReturn(cohort);
        when(registrations.countByCampaign_IdAndLocationSnapshot_BuildingIdAndStatusIn(eq("c1"), eq("b1"), any()))
                .thenReturn(inBuilding);
    }

    private void assertQuotas(int total, int cohort, int inBuilding) {
        assertEquals(total, campaign.getTotalQuota());
        assertEquals(cohort, audience.getQuota());
        assertEquals(inBuilding, buildingQuota.getQuota());
    }

    @Test
    void fullQuotaBlocksSelfRegistration() {
        used(70, 50, 30);
        assertThrows(ApiException.class, () -> policy.requireAvailable(campaign, audience, building));
        assertQuotas(80, 50, 40);
    }

    @Test
    void makeRoomRaisesEveryFullQuotaByOne() {
        used(80, 50, 40);
        policy.makeRoom(campaign, audience, building);
        assertQuotas(81, 51, 41);
        policy.requireAvailable(campaign, audience, building);
    }

    @Test
    void makeRoomRaisesOnlyTheFullQuota() {
        used(70, 50, 30);
        policy.makeRoom(campaign, audience, building);
        assertQuotas(80, 51, 40);
    }

    @Test
    void makeRoomKeepsQuotasWithFreePlaces() {
        used(10, 5, 5);
        policy.makeRoom(campaign, audience, building);
        assertQuotas(80, 50, 40);
    }

    @Test
    void allCohortsFollowsCampaignQuota() {
        audience.setAudienceCode(RegistrationCampaignService.ALL_AUDIENCE);
        audience.setQuota(80);
        used(80, 0, 10);
        policy.makeRoom(campaign, audience, building);
        assertQuotas(81, 81, 40);
    }
}
