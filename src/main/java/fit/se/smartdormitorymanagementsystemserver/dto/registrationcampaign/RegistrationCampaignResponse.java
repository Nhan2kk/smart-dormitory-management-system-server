package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignScopeType;
import java.time.OffsetDateTime;
import java.util.List;

public record RegistrationCampaignResponse(
        String id,
        String code,
        String name,
        OffsetDateTime registrationStart,
        OffsetDateTime registrationEnd,
        String checkInInstructions,
        int totalQuota,
        RegistrationCampaignScopeType scopeType,
        List<String> selectedBuildingIds,
        List<RegistrationCampaignAudienceRequest> audiences,
        String description,
        String status,
        long registeredCount,
        boolean hasRegistrations,
        String createdBy,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        OffsetDateTime closedEarlyAt,
        OffsetDateTime cancelledAt,
        long version,
        /** Chỉ tiêu theo tòa (rỗng khi phạm vi toàn KTX). */
        List<RegistrationCampaignBuildingQuotaResponse> buildingQuotas) {}
