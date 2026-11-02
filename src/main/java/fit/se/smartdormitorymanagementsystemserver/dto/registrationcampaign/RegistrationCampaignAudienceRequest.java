package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import java.time.OffsetDateTime;

/** Đối tượng sinh viên được đăng ký trong đợt. */
public record RegistrationCampaignAudienceRequest(
        String audienceCode,
        OffsetDateTime registrationStart,
        OffsetDateTime registrationEnd,
        OffsetDateTime checkInStart,
        OffsetDateTime checkInEnd,
        Integer quota) {}
