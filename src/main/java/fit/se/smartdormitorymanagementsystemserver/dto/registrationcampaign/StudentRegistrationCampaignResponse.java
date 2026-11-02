package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignScopeType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Đợt đăng ký hiển thị cho sinh viên. */
public record StudentRegistrationCampaignResponse(
        String id,
        String code,
        String name,
        OffsetDateTime registrationStart,
        OffsetDateTime registrationEnd,
        String checkInInstructions,
        RegistrationCampaignScopeType scopeType,
        List<String> selectedBuildingIds,
        List<StudentRegistrationCampaignAudienceResponse> audiences,
        String description,
        int totalQuota,
        LocalDate stayStartDate,
        LocalDate stayEndDate,
        BigDecimal stayMonths) {}
