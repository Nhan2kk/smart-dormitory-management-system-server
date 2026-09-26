package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignPaymentMode;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignScopeType;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignSemester;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record RegistrationCampaignResponse(
        String id,
        String code,
        String name,
        String academicYear,
        RegistrationCampaignSemester semester,
        OffsetDateTime registrationStart,
        OffsetDateTime registrationEnd,
        RegistrationCampaignPaymentMode paymentMode,
        Integer paymentWindowMinutes,
        OffsetDateTime paymentDeadline,
        OffsetDateTime checkInStart,
        OffsetDateTime checkInEnd,
        String checkInInstructions,
        LocalDate stayStart,
        LocalDate stayEnd,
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
        long version) {}
