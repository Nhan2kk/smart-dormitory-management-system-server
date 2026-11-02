package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignBuildingQuota;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu chỉ tiêu theo tòa của đợt đăng ký (PostgreSQL). */
public interface RegistrationCampaignBuildingQuotaRepository
        extends JpaRepository<RegistrationCampaignBuildingQuota, String> {
    /** Các bản ghi theo campaign.id. */
    List<RegistrationCampaignBuildingQuota> findByCampaign_Id(String campaignId);

    /** Bản ghi theo campaign.id và buildingId. */
    Optional<RegistrationCampaignBuildingQuota> findByCampaign_IdAndBuildingId(String campaignId, String buildingId);

    /** Xóa các bản ghi theo campaign.id. */
    void deleteByCampaign_Id(String campaignId);
}
