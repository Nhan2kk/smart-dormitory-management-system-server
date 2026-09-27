package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

/**
 * state: OPEN (đang có đợt mở), UPCOMING (chưa tới giờ, campaign là đợt gần nhất sắp diễn ra),
 * NONE (không có đợt nào đang mở hoặc sắp diễn ra). message là câu hiển thị sẵn cho UPCOMING/NONE.
 */
public record StudentRegistrationCampaignStateResponse(
        String state, String message, StudentRegistrationCampaignResponse campaign) {}
