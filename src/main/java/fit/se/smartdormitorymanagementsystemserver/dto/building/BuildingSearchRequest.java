package fit.se.smartdormitorymanagementsystemserver.dto.building;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Bộ lọc tìm tòa nhà (từ khóa, trạng thái, giới tính, phân trang). */
public record BuildingSearchRequest(
        @Min(0) int page,
        @Min(1) @Max(100) int size,
        String keyword,
        String status,
        String sortBy,
        String sortDirection,
        /** Đợt sinh viên đang đăng ký (chỉ dùng ở API sinh viên): giới tính tòa trả về theo kỳ của đợt. */
        String campaignId,
        /** API sinh viên: chỉ lấy tòa có phòng thuộc tầng hợp giới tính của sinh viên, dùng cho chuyển phòng. */
        Boolean forTransfer) {}
