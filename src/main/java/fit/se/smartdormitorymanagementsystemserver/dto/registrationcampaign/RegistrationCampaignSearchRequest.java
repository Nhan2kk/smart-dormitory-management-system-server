package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import java.time.LocalDate;

/** Bộ lọc tìm đợt đăng ký. */
public record RegistrationCampaignSearchRequest(
        Integer page,
        Integer size,
        String keyword,
        String status,
        LocalDate fromDate,
        LocalDate toDate,
        String sortBy,
        String sortDirection) {}
