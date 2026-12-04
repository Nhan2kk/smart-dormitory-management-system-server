package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignAudience;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignBuildingQuotaRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Chỉ tiêu của đợt đăng ký (toàn đợt, theo khóa, theo tòa). Sinh viên tự đăng ký thì phải còn chỉ tiêu; nhân viên đăng
 * ký hộ thì chỉ tiêu đã hết được nâng thêm một suất. Nơi gọi đang khóa bản ghi đợt.
 */
@Component
@RequiredArgsConstructor
public class CampaignQuotaPolicy {
    private static final List<RegistrationStatus> OCCUPYING = RegistrationCampaignService.OCCUPYING_STATUSES;

    private final RegistrationRepository registrationRepository;
    private final RegistrationCampaignBuildingQuotaRepository buildingQuotaRepository;

    /** Đợt, khóa và tòa phải còn chỉ tiêu cho một đơn mới. */
    public void requireAvailable(
            RegistrationCampaign campaign, RegistrationCampaignAudience audience, Building building) {
        if (usedInCampaign(campaign) >= campaign.getTotalQuota()) {
            throw new ApiException(HttpStatus.CONFLICT, "Đợt đăng ký đã hết chỉ tiêu");
        }
        if (!isAllCohorts(audience) && audience.getQuota() != null
                && usedByAudience(campaign, audience) >= audience.getQuota()) {
            throw new ApiException(HttpStatus.CONFLICT, "Khóa " + audience.getAudienceCode() + " đã hết lượt đăng ký");
        }
        buildingQuotaRepository.findByCampaign_IdAndBuildingId(campaign.getId(), building.getId()).ifPresent(quota -> {
            if (usedInBuilding(campaign, building) >= quota.getQuota()) {
                throw new ApiException(HttpStatus.CONFLICT, building.getName() + " đã hết chỗ trong đợt đăng ký này");
            }
        });
    }

    /** Nâng các chỉ tiêu đã hết (đợt, khóa, tòa) vừa đủ cho một đơn mới; chỉ tiêu còn suất thì giữ nguyên. */
    public void makeRoom(RegistrationCampaign campaign, RegistrationCampaignAudience audience, Building building) {
        campaign.setTotalQuota(atLeastOneMore(campaign.getTotalQuota(), usedInCampaign(campaign)));
        if (audience.getQuota() != null) {
            audience.setQuota(atLeastOneMore(audience.getQuota(), usedByAudience(campaign, audience)));
        }
        buildingQuotaRepository.findByCampaign_IdAndBuildingId(campaign.getId(), building.getId())
                .ifPresent(quota -> quota.setQuota(
                        atLeastOneMore(quota.getQuota(), usedInBuilding(campaign, building))));
    }

    /** Chỉ tiêu đủ cho số suất đã dùng cộng một đơn mới. */
    private static int atLeastOneMore(int quota, long used) {
        return Math.max(quota, Math.toIntExact(used + 1));
    }

    /** Nhóm "Tất cả" dùng chung chỉ tiêu của đợt. */
    private static boolean isAllCohorts(RegistrationCampaignAudience audience) {
        return RegistrationCampaignService.ALL_AUDIENCE.equals(audience.getAudienceCode());
    }

    /** Số suất đã dùng của cả đợt. */
    private long usedInCampaign(RegistrationCampaign campaign) {
        return registrationRepository.countByCampaign_IdAndStatusIn(campaign.getId(), OCCUPYING);
    }

    /** Số suất đã dùng của khóa; nhóm "Tất cả" tính cả đợt. */
    private long usedByAudience(RegistrationCampaign campaign, RegistrationCampaignAudience audience) {
        return isAllCohorts(audience)
                ? usedInCampaign(campaign)
                : registrationRepository.countByCampaign_IdAndCohortAndStatusIn(
                        campaign.getId(), audience.getAudienceCode(), OCCUPYING);
    }

    /** Số suất đã dùng của tòa. */
    private long usedInBuilding(RegistrationCampaign campaign, Building building) {
        return registrationRepository.countByCampaign_IdAndLocationSnapshot_BuildingIdAndStatusIn(
                campaign.getId(), building.getId(), OCCUPYING);
    }
}
