package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import java.time.LocalDate;

/** Bộ lọc tìm đợt đăng ký; {@code stayTermId} là id kỳ lưu trú, bỏ trống thì lấy mọi kỳ. */
public record RegistrationCampaignSearchRequest(
        Integer page,
        Integer size,
        String keyword,
        String status,
        String stayTermId,
        LocalDate fromDate,
        LocalDate toDate,
        String sortBy,
        String sortDirection) {}
