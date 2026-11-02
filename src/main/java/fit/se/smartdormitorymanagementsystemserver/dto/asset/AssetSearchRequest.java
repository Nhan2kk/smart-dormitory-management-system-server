package fit.se.smartdormitorymanagementsystemserver.dto.asset;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Bộ lọc tìm tài sản (phòng, loại, tình trạng, từ khóa, phân trang). */
public record AssetSearchRequest(
        @Min(value = 0, message = "page phải từ 0") int page,
        @Min(value = 1, message = "size phải từ 1")
                @Max(value = 100, message = "size không được vượt quá 100")
                int size,
        String keyword,
        String buildingId,
        String floorId,
        String roomId,
        String type,
        String condition,
        String status,
        String sortBy,
        String sortDirection) {}
