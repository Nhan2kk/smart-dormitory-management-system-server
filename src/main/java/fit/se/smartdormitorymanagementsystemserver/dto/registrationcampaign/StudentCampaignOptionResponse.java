package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import java.util.List;

/**
 * Một đợt (đang mở hoặc sắp mở) đối với sinh viên đang đăng nhập. eligible = sinh viên đặt giường được ngay ở đợt
 * này; nếu false, reason là câu giải thích (vd "Đợt đăng ký này chỉ dành cho khóa 2026-2027, 2025-2026").
 */
public record StudentCampaignOptionResponse(
        StudentRegistrationCampaignResponse campaign,
        /** "OPEN" | "UPCOMING" theo khung giờ của đợt. */
        String state,
        boolean eligible,
        String reason,
        /** Nhóm đối tượng áp dụng cho sinh viên (khóa của sinh viên hoặc "ALL"); null nếu không thuộc đợt. */
        StudentRegistrationCampaignAudienceResponse audience,
        Long cohortRemaining,
        long totalRemaining,
        /** Tòa của đợt kèm chỗ còn lại (remaining null = không giới hạn theo tòa). */
        List<BuildingRemaining> buildings) {

    /** Chỉ tiêu còn lại của một tòa cho sinh viên chọn. */
    public record BuildingRemaining(String buildingId, String buildingName, Integer quota, Long remaining) {}
}
