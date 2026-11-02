package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignAudience;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu đối tượng được đăng ký của đợt (PostgreSQL). */
public interface RegistrationCampaignAudienceRepository extends JpaRepository<RegistrationCampaignAudience, String> {
    /** Các bản ghi theo campaign.id, sắp theo registrationStart tăng dần. */
    List<RegistrationCampaignAudience> findByCampaign_IdOrderByRegistrationStartAsc(String campaignId);

    /** Xóa các bản ghi theo campaign.id. */
    void deleteByCampaign_Id(String campaignId);
}
