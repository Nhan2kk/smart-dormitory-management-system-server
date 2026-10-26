package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignBuildingQuota;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistrationCampaignBuildingQuotaRepository
        extends JpaRepository<RegistrationCampaignBuildingQuota, String> {
    List<RegistrationCampaignBuildingQuota> findByCampaign_Id(String campaignId);

    Optional<RegistrationCampaignBuildingQuota> findByCampaign_IdAndBuildingId(String campaignId, String buildingId);

    void deleteByCampaign_Id(String campaignId);
}
