package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignScopeType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * audiences: mỗi phần tử là 1 khóa được phép đăng ký — audienceCode là năm học nhập học "yyyy-yyyy" (vd
 * "2026-2027") hoặc "ALL" (mọi khóa), kèm khung giờ đăng ký/nhận phòng và chỉ tiêu riêng của khóa.
 * buildingQuotas: chỉ tiêu theo tòa, bắt buộc khi scopeType = SELECTED_BUILDINGS (selectedBuildingIds có thể bỏ
 * trống — BE lấy theo buildingQuotas).
 * stayTermId: kỳ lưu trú của đợt (bắt buộc); một kỳ có nhiều đợt.
 * stayStartDate: ngày bắt đầu ở của đợt, nằm trong kỳ; để trống = ngày đầu kỳ. stayEndDate bị bỏ qua: ngày kết thúc
 * ở luôn là ngày kết thúc kỳ. Số tháng N do BE tự tính.
 */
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
        Long version,
        List<RegistrationCampaignBuildingQuotaRequest> buildingQuotas,
        LocalDate stayStartDate,
        LocalDate stayEndDate,
        String stayTermId) {}
