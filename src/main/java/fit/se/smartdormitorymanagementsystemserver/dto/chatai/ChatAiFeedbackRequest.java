package fit.se.smartdormitorymanagementsystemserver.dto.chatai;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** Đánh giá hữu ích/không hữu ích cho một câu trả lời. */
public record ChatAiFeedbackRequest(
        @Min(1) @Max(5) int rating,
        @Size(max = 1000) String comment) {}
