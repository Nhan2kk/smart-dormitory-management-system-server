package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentCampaignOptionResponse.BuildingRemaining;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentCampaignOptionResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentRegistrationCampaignAudienceResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentRegistrationCampaignResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentRegistrationCampaignStateResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignAudience;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignAudienceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignBuildingQuotaRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Trang "Đăng ký KTX" của sinh viên: liệt kê mọi đợt đang mở và sắp mở (có thể nhiều đợt song song), cho biết sinh
 * viên có đăng ký được ở từng đợt không (theo khóa/khung giờ của khóa/chỉ tiêu) và số lượt, số chỗ còn lại.
 */
@Service
public class StudentRegistrationCampaignService {
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    private final RegistrationCampaignRepository campaignRepository;
    private final RegistrationCampaignAudienceRepository audienceRepository;
    private final RegistrationCampaignBuildingQuotaRepository buildingQuotaRepository;
    private final RegistrationCampaignService campaignService;
    private final CurrentUserService currentUserService;
    private final StudentCohortResolver cohortResolver;

    public StudentRegistrationCampaignService(
            RegistrationCampaignRepository campaignRepository,
            RegistrationCampaignAudienceRepository audienceRepository,
            RegistrationCampaignBuildingQuotaRepository buildingQuotaRepository,
            RegistrationCampaignService campaignService,
            CurrentUserService currentUserService,
            StudentCohortResolver cohortResolver) {
        this.campaignRepository = campaignRepository;
        this.audienceRepository = audienceRepository;
        this.buildingQuotaRepository = buildingQuotaRepository;
        this.campaignService = campaignService;
        this.currentUserService = currentUserService;
        this.cohortResolver = cohortResolver;
    }

    @Transactional(readOnly = true)
    public StudentRegistrationCampaignStateResponse current() {
        Student student = currentUserService.getCurrentStudent();
        String cohort = cohortResolver.cohortOf(student);
        Gender gender = cohortResolver.genderOf(student);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        List<StudentCampaignOptionResponse> options = new ArrayList<>();
        campaignRepository.findOpen(now).forEach(campaign -> options.add(option(campaign, "OPEN", cohort, now)));
        List<RegistrationCampaign> upcoming = campaignRepository.findUpcoming(now);
        upcoming.forEach(campaign -> options.add(option(campaign, "UPCOMING", cohort, now)));

        StudentCampaignOptionResponse firstEligible =
                options.stream().filter(StudentCampaignOptionResponse::eligible).findFirst().orElse(null);
        StudentCampaignOptionResponse firstOpen =
                options.stream().filter(item -> "OPEN".equals(item.state())).findFirst().orElse(null);

        String state;
        String message;
        StudentRegistrationCampaignResponse primary;
        if (firstEligible != null) {
            state = "OPEN";
            message = null;
            primary = firstEligible.campaign();
        } else if (firstOpen != null) {
            state = "NOT_ELIGIBLE";
            message = firstOpen.reason();
            primary = firstOpen.campaign();
        } else if (!upcoming.isEmpty()) {
            RegistrationCampaign next = upcoming.get(0);
            state = "UPCOMING";
            message = "Chưa tới đợt đăng ký, đợt đăng ký gần nhất bắt đầu từ ngày "
                    + formatDate(next.getRegistrationStart()) + " đến ngày " + formatDate(next.getRegistrationEnd());
            primary = options.get(options.size() - upcoming.size()).campaign();
        } else {
            state = "NONE";
            message = "Hiện chưa có đợt đăng ký KTX nào";
            primary = null;
        }
        return new StudentRegistrationCampaignStateResponse(
                state, message, primary, options, cohort, cohortResolver.yearOfStudy(cohort),
                gender != null ? gender.toWireValue() : null);
    }

    private StudentCampaignOptionResponse option(
            RegistrationCampaign campaign, String state, String cohort, OffsetDateTime now) {
        List<RegistrationCampaignAudience> audiences =
                audienceRepository.findByCampaign_IdOrderByRegistrationStartAsc(campaign.getId());
        RegistrationCampaignAudience audience = matchAudience(audiences, cohort);
        RegistrationCampaignService.Usage usage = campaignService.usageOf(campaign.getId());
        long totalRemaining = Math.max(0, campaign.getTotalQuota() - usage.total().used());
        Long cohortRemaining = audience == null ? null
                : RegistrationCampaignService.ALL_AUDIENCE.equals(audience.getAudienceCode())
                        ? totalRemaining
                        : Math.max(0, audience.getQuota() - usage.cohortUsed(audience.getAudienceCode()));

        String reason = null;
        if (audience == null) {
            reason = cohort == null
                    ? "Hồ sơ của bạn chưa có năm nhập học, vui lòng liên hệ BQL để cập nhật trước khi đăng ký"
                    : "Đợt đăng ký này chỉ dành cho khóa "
                            + RegistrationCampaignService.describeCohorts(audiences)
                            + " (khóa của bạn: " + cohort + ")";
        } else if (now.isBefore(audience.getRegistrationStart())) {
            reason = label(audience) + " mở đăng ký từ " + formatDateTime(audience.getRegistrationStart());
        } else if (!now.isBefore(audience.getRegistrationEnd())) {
            reason = "Thời gian đăng ký của " + label(audience).toLowerCase() + " đã kết thúc";
        } else if (totalRemaining <= 0) {
            reason = "Đợt đăng ký đã đủ chỉ tiêu";
        } else if (cohortRemaining != null && cohortRemaining <= 0) {
            reason = label(audience) + " đã hết lượt đăng ký";
        }

        List<BuildingRemaining> buildings = buildingQuotaRepository.findByCampaign_Id(campaign.getId()).stream()
                .map(quota -> new BuildingRemaining(
                        quota.getBuilding().getId(), quota.getBuilding().getName(), quota.getQuota(),
                        Math.max(0L, quota.getQuota() - usage.buildingUsed(quota.getBuilding().getId()))))
                .toList();

        return new StudentCampaignOptionResponse(
                toResponse(campaign, audiences), state, "OPEN".equals(state) && reason == null, reason,
                audience != null ? toAudience(audience) : null, cohortRemaining, totalRemaining, buildings);
    }

    /** Khóa của sinh viên, hoặc nhóm "ALL" nếu đợt mở cho mọi khóa. */
    static RegistrationCampaignAudience matchAudience(List<RegistrationCampaignAudience> audiences, String cohort) {
        RegistrationCampaignAudience all = null;
        for (RegistrationCampaignAudience audience : audiences) {
            if (RegistrationCampaignService.ALL_AUDIENCE.equalsIgnoreCase(audience.getAudienceCode())) {
                all = audience;
            } else if (cohort != null && cohort.equals(audience.getAudienceCode())) {
                return audience;
            }
        }
        return all;
    }

    private static String label(RegistrationCampaignAudience audience) {
        return RegistrationCampaignService.ALL_AUDIENCE.equals(audience.getAudienceCode())
                ? "Đợt đăng ký" : "Khóa " + audience.getAudienceCode();
    }

    private String formatDate(OffsetDateTime value) {
        return value.atZoneSameInstant(VIETNAM_ZONE).format(DATE_FORMAT);
    }

    private String formatDateTime(OffsetDateTime value) {
        return value.atZoneSameInstant(VIETNAM_ZONE).format(DATE_TIME_FORMAT);
    }

    private static StudentRegistrationCampaignAudienceResponse toAudience(RegistrationCampaignAudience audience) {
        return new StudentRegistrationCampaignAudienceResponse(
                audience.getAudienceCode(), audience.getRegistrationStart(), audience.getRegistrationEnd(),
                audience.getCheckInStart(), audience.getCheckInEnd(), audience.getQuota());
    }

    private StudentRegistrationCampaignResponse toResponse(
            RegistrationCampaign campaign, List<RegistrationCampaignAudience> audiences) {
        return new StudentRegistrationCampaignResponse(
                campaign.getId(), campaign.getCode(), campaign.getName(),
                campaign.getRegistrationStart(), campaign.getRegistrationEnd(),
                campaign.getCheckInInstructions(), campaign.getScopeType(),
                campaign.getSelectedBuildings().stream().map(Building::getId).toList(),
                audiences.stream().map(StudentRegistrationCampaignService::toAudience).toList(),
                campaign.getDescription(), campaign.getTotalQuota(),
                campaign.getStayStartDate(), campaign.getStayEndDate(), campaign.getStayMonths());
    }
}
