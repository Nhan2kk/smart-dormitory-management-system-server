package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import java.util.List;

/**
 * state: OPEN (có ít nhất 1 đợt sinh viên đăng ký được ngay), NOT_ELIGIBLE (có đợt đang mở nhưng không dành cho
 * khóa của sinh viên / chưa tới giờ của khóa), UPCOMING (chỉ có đợt sắp mở), NONE (không có đợt nào).
 * campaign: đợt đầu tiên đăng ký được (giữ tương thích FE cũ); campaigns: mọi đợt đang mở/sắp mở song song.
 */
public record StudentRegistrationCampaignStateResponse(
        String state,
        String message,
        StudentRegistrationCampaignResponse campaign,
        List<StudentCampaignOptionResponse> campaigns,
        /** Khóa (năm học nhập học) của sinh viên, vd "2026-2027"; null nếu hồ sơ thiếu dữ liệu. */
        String cohort,
        Integer yearOfStudy,
        /** "male" | "female" | null. */
        String gender) {}
