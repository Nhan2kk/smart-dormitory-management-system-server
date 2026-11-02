package fit.se.smartdormitorymanagementsystemserver.dto.student;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Bộ lọc tìm sinh viên (từ khóa, trạng thái, giới tính, khóa, phòng, phân trang). */
public record StudentSearchRequest(
        @Min(value = 0, message = "page phải từ 0") int page,
        @Min(value = 1, message = "size phải từ 1")
                @Max(value = 500, message = "size không được vượt quá 500")
                int size,
        String keyword,
        String status,
        String faculty,
        String course,
        String roomNumber,
        String residencyStatus,
        String sortBy,
        String sortDirection) {}
