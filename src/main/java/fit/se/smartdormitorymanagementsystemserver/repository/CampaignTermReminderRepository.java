package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.CampaignTermReminder;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CampaignTermReminderRepository extends JpaRepository<CampaignTermReminder, String> {
    boolean existsByCampaignIdAndKindAndMilestone(String campaignId, String kind, int milestone);

    boolean existsByCampaignIdAndKindAndMilestoneLessThanEqual(String campaignId, String kind, int milestone);
}
