package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignScopeType;
import java.time.OffsetDateTime;
import java.util.List;

public record RegistrationCampaignSaveRequest(
        String name,
        OffsetDateTime registrationStart,
        OffsetDateTime registrationEnd,
        String checkInInstructions,
        Integer totalQuota,
        RegistrationCampaignScopeType scopeType,
        List<String> selectedBuildingIds,
        List<RegistrationCampaignAudienceRequest> audiences,
        String description,
        Long version) {}
