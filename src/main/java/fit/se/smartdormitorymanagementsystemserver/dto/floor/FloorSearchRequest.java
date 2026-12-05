package fit.se.smartdormitorymanagementsystemserver.dto.floor;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Bộ lọc tìm tầng (tòa, trạng thái, giới tính, phân trang). */
public record FloorSearchRequest(
        @Min(0) int page,
        @Min(1) @Max(100) int size,
        String keyword,
        String buildingId,
        String status,
        /** Lọc theo phân khu: "male" | "female" | "none" (chưa phân khu); null = tất cả. */
        String gender,
        String sortBy,
        String sortDirection,
        /** Đợt sinh viên đang đăng ký (chỉ dùng ở API sinh viên): giới tính tầng trả về theo kỳ của đợt. */
        String campaignId) {}
