package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignAudienceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignBuildingQuotaRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Xóa đợt đăng ký là xóa mềm và chỉ áp dụng cho đợt chưa từng có đơn. */
class RegistrationCampaignDeleteTest {
    private final RegistrationCampaignRepository campaigns = mock(RegistrationCampaignRepository.class);
    private final RegistrationRepository registrations = mock(RegistrationRepository.class);
    private final RegistrationCampaignService service = new RegistrationCampaignService(
            campaigns, mock(RegistrationCampaignAudienceRepository.class),
            mock(RegistrationCampaignBuildingQuotaRepository.class), registrations, mock(BuildingRepository.class),
            mock(FloorRepository.class), mock(BedRepository.class), mock(CurrentUserService.class),
            mock(AuditLogService.class), mock(StudentCohortResolver.class), mock(StayTermService.class),
            mock(TermGenderService.class), new TermBedPolicy(registrations));
    private final RegistrationCampaign campaign = new RegistrationCampaign();

    /** Một đợt đang mở. */
    @BeforeEach
    void setUp() {
        campaign.setId("c");
        campaign.setCode("DK26TEST");
        campaign.setName("Đợt thử");
        campaign.setRegistrationStart(OffsetDateTime.now().minusDays(1));
        campaign.setRegistrationEnd(OffsetDateTime.now().plusDays(1));
        when(campaigns.findByIdForUpdate("c")).thenReturn(Optional.of(campaign));
    }

    @Test
    void marksCampaignWithoutRegistrationsAsDeletedAndKeepsTheRow() {
        service.delete("c");

        assertTrue(campaign.isDeleted());
        verify(campaigns).saveAndFlush(campaign);
        verify(campaigns, never()).delete(any(RegistrationCampaign.class));
    }

    @Test
    void refusesCampaignThatEverHadARegistration() {
        when(registrations.existsByCampaign_Id("c")).thenReturn(true);

        ApiException error = assertThrows(ApiException.class, () -> service.delete("c"));

        assertEquals(409, error.getStatus().value());
        assertFalse(campaign.isDeleted());
        verify(campaigns, never()).saveAndFlush(any());
    }

    /** Khóa đợt trước rồi mới kiểm tra đơn, nếu không một đơn tạo cùng lúc có thể lọt qua. */
    @Test
    void locksTheCampaignBeforeCheckingRegistrations() {
        service.delete("c");

        var order = inOrder(campaigns, registrations);
        order.verify(campaigns).findByIdForUpdate("c");
        order.verify(registrations).existsByCampaign_Id("c");
    }

    @Test
    void missingOrAlreadyDeletedCampaignIsNotFound() {
        when(campaigns.findByIdForUpdate("c")).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> service.delete("c"));

        assertEquals(404, error.getStatus().value());
    }
}
