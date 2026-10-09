package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignBuildingQuota;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistrationCampaignBuildingQuotaRepository
        extends JpaRepository<RegistrationCampaignBuildingQuota, String> {
    List<RegistrationCampaignBuildingQuota> findByCampaignId(String campaignId);

    Optional<RegistrationCampaignBuildingQuota> findByCampaignIdAndBuildingId(String campaignId, String buildingId);

    void deleteByCampaignId(String campaignId);
}
