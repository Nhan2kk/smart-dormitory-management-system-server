package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.CampaignTermReminder;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu lần nhắc sắp hết kỳ ở của đợt đăng ký (PostgreSQL). */
public interface CampaignTermReminderRepository extends JpaRepository<CampaignTermReminder, String> {
    /** Có bản ghi nào theo campaign.id và kind và milestone. */
    boolean existsByCampaign_IdAndKindAndMilestone(String campaignId, String kind, int milestone);

    /** Có bản ghi nào theo campaign.id và kind và milestone ≤ tham số. */
    boolean existsByCampaign_IdAndKindAndMilestoneLessThanEqual(String campaignId, String kind, int milestone);
}
