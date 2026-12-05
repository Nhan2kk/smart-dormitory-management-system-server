package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignScopeType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Đợt đăng ký kèm thời gian, đối tượng, chỉ tiêu và thống kê. */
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
        List<RegistrationCampaignBuildingQuotaResponse> buildingQuotas,
        LocalDate stayStartDate,
        LocalDate stayEndDate,
        /** Số tháng của kỳ (N) theo quy tắc 15 ngày. */
        BigDecimal stayMonths,
        /** Trạng thái kỳ: NOT_STARTED | IN_TERM | ENDED; null với đợt cũ. */
        String stayStatus,
        /** Cảnh báo không chặn lưu (vd CB01 ngày bắt đầu kỳ 29–31). */
        List<String> warnings,
        /** Kỳ lưu trú của đợt; null với đợt cũ chưa gắn kỳ. */
        String stayTermId,
        String stayTermCode,
        String stayTermName) {}
