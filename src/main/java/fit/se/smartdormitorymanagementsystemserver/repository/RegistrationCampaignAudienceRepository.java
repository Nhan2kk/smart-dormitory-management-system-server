package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignAudience;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistrationCampaignAudienceRepository extends JpaRepository<RegistrationCampaignAudience, String> {
    List<RegistrationCampaignAudience> findByCampaign_IdOrderByRegistrationStartAsc(String campaignId);

    void deleteByCampaign_Id(String campaignId);
}
