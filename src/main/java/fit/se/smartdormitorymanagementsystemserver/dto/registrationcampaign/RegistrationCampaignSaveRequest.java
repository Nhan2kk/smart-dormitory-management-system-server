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
 * stayStartDate/stayEndDate: kỳ lưu trú cố định của đợt (ngày kết thúc kỳ tính là ngày ở); số tháng N do BE tự tính.
 * confirmOverlap: true khi người dùng đã xác nhận lưu dù kỳ lưu trú trùng đợt khác (RB04_CONFIRM_REQUIRED).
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
        Boolean confirmOverlap) {}
