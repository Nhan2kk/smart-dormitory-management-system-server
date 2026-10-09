package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import java.time.OffsetDateTime;

public record StudentRegistrationCampaignAudienceResponse(
        String audienceCode,
        OffsetDateTime registrationStart,
        OffsetDateTime registrationEnd,
        OffsetDateTime checkInStart,
        OffsetDateTime checkInEnd,
        Integer quota) {}
