package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.CampaignTermReminder;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CampaignTermReminderRepository extends JpaRepository<CampaignTermReminder, String> {
    boolean existsByCampaign_IdAndKindAndMilestone(String campaignId, String kind, int milestone);

    boolean existsByCampaign_IdAndKindAndMilestoneLessThanEqual(String campaignId, String kind, int milestone);
}
