package fit.se.smartdormitorymanagementsystemserver.dto.room;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Bộ lọc tìm phòng (tòa, tầng, trạng thái, giới tính, từ khóa, phân trang). */
public record RoomSearchRequest(
        @Min(value = 0, message = "page phải từ 0") int page,
        @Min(value = 1, message = "size phải từ 1")
                @Max(value = 100, message = "size không được vượt quá 100")
                int size,
        String keyword,
        String buildingId,
        String floorId,
        String status,
        String sortBy,
        String sortDirection,
        /** API sinh viên: chỉ lấy phòng thuộc tầng hợp giới tính của sinh viên, dùng cho chuyển phòng. */
        Boolean forTransfer) {}
