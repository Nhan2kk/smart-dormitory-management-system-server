package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

/** Chỉ tiêu chỗ của đợt tại một tòa (bắt buộc với mỗi tòa khi phạm vi là SELECTED_BUILDINGS). */
public record RegistrationCampaignBuildingQuotaRequest(String buildingId, Integer quota) {}
