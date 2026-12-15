package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import java.util.List;

/** Số giường còn trống cho một đợt theo từng tòa đang hoạt động — mức tối đa của chỉ tiêu đợt và chỉ tiêu tòa. */
public record CampaignFreeBedsResponse(List<BuildingFreeBeds> buildings) {
    /** Số giường còn trống của một tòa (0 nếu đã hết). */
    public record BuildingFreeBeds(String buildingId, String buildingName, long freeBeds) {}
}
