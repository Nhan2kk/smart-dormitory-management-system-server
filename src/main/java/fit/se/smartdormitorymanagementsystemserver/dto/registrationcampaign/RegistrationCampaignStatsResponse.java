package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Thống kê lượt đăng ký của đợt. used = đơn đang chiếm suất (chờ thanh toán + đã thanh toán + đã duyệt),
 * pending = phần chờ thanh toán (có thể được trả lại nếu hết hạn/huỷ), remaining = quota - used (null nếu không
 * giới hạn).
 */
public record RegistrationCampaignStatsResponse(
        QuotaUsage total, List<CohortUsage> cohorts, List<BuildingUsage> buildings) {

    public record QuotaUsage(Integer quota, long used, long pending, Long remaining) {}

    public record CohortUsage(
            String cohort,
            /** Năm thứ mấy trong năm học hiện tại (1 = năm nhất); null với "ALL". */
            Integer yearOfStudy,
            OffsetDateTime registrationStart,
            OffsetDateTime registrationEnd,
            QuotaUsage usage) {}

    public record BuildingUsage(
            String buildingId,
            String buildingName,
            QuotaUsage usage,
            /** Giường còn trống thực tế trong tòa (không tính phòng bảo trì). */
            long freeBeds,
            List<FloorUsage> floors) {}

    public record FloorUsage(String floorId, String floorName, String gender, long freeBeds) {}
}
