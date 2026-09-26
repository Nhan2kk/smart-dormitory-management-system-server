package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignSemester;
import java.time.LocalDate;

public record RegistrationCampaignSearchRequest(
        Integer page,
        Integer size,
        String keyword,
        String academicYear,
        RegistrationCampaignSemester semester,
        String status,
        LocalDate fromDate,
        LocalDate toDate) {}
