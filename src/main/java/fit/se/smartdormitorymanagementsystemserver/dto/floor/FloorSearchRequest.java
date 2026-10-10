package fit.se.smartdormitorymanagementsystemserver.dto.floor;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record FloorSearchRequest(
        @Min(0) int page,
        @Min(1) @Max(100) int size,
        String keyword,
        String buildingId,
        String status,
        /** Lọc theo phân khu: "male" | "female" | "none" (chưa phân khu); null = tất cả. */
        String gender,
        String sortBy,
        String sortDirection) {}
