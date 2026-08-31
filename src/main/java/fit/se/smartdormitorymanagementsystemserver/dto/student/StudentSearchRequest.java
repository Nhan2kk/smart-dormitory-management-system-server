package fit.se.smartdormitorymanagementsystemserver.dto.student;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record StudentSearchRequest(
        @Min(value = 0, message = "page phải từ 0") int page,
        @Min(value = 1, message = "size phải từ 1")
                @Max(value = 100, message = "size không được vượt quá 100")
                int size,
        String keyword,
        String status,
        String faculty,
        String course,
        String roomNumber,
        String residencyStatus) {}
