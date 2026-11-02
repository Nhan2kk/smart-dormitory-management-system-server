package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import java.time.OffsetDateTime;

/** Sinh viên có thuộc đối tượng của đợt đăng ký không, kèm lý do. */
public record StudentRegistrationCampaignAudienceResponse(
        String audienceCode,
        OffsetDateTime registrationStart,
        OffsetDateTime registrationEnd,
        OffsetDateTime checkInStart,
        OffsetDateTime checkInEnd,
        Integer quota) {}
