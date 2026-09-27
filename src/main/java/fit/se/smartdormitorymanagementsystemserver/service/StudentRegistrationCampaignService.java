package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentRegistrationCampaignAudienceResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentRegistrationCampaignResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentRegistrationCampaignStateResponse;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignAudienceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentRegistrationCampaignService {
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RegistrationCampaignRepository campaignRepository;
    private final RegistrationCampaignAudienceRepository audienceRepository;

    public StudentRegistrationCampaignService(
            RegistrationCampaignRepository campaignRepository,
            RegistrationCampaignAudienceRepository audienceRepository) {
        this.campaignRepository = campaignRepository;
        this.audienceRepository = audienceRepository;
    }

    /** Đợt đang mở được ưu tiên; nếu không có thì trả đợt sắp diễn ra gần nhất. */
    @Transactional(readOnly = true)
    public StudentRegistrationCampaignStateResponse current() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        List<RegistrationCampaign> open = campaignRepository.findOpen(now);
        if (!open.isEmpty()) {
            return new StudentRegistrationCampaignStateResponse("OPEN", null, toResponse(open.get(0)));
        }
        List<RegistrationCampaign> upcoming = campaignRepository.findUpcoming(now);
        if (!upcoming.isEmpty()) {
            RegistrationCampaign next = upcoming.get(0);
            String message = "Chưa tới đợt đăng ký, đợt đăng ký gần nhất bắt đầu từ ngày "
                    + formatDate(next.getRegistrationStart()) + " đến ngày " + formatDate(next.getRegistrationEnd());
            return new StudentRegistrationCampaignStateResponse("UPCOMING", message, toResponse(next));
        }
        return new StudentRegistrationCampaignStateResponse("NONE", "Hiện chưa có đợt đăng ký KTX nào", null);
    }

    private String formatDate(OffsetDateTime value) {
        return value.atZoneSameInstant(VIETNAM_ZONE).format(DATE_FORMAT);
    }

    private StudentRegistrationCampaignResponse toResponse(RegistrationCampaign campaign) {
        List<StudentRegistrationCampaignAudienceResponse> audiences = audienceRepository
                .findByCampaignIdOrderByRegistrationStartAsc(campaign.getId()).stream()
                .map(audience -> new StudentRegistrationCampaignAudienceResponse(
                        audience.getAudienceCode(), audience.getRegistrationStart(),
                        audience.getRegistrationEnd(), audience.getCheckInStart(), audience.getCheckInEnd()))
                .toList();
        return new StudentRegistrationCampaignResponse(
                campaign.getId(), campaign.getCode(), campaign.getName(),
                campaign.getRegistrationStart(), campaign.getRegistrationEnd(),
                campaign.getCheckInInstructions(), campaign.getScopeType(),
                campaign.getSelectedBuildings().stream().map(Building::getId).toList(),
                audiences, campaign.getDescription());
    }
}
