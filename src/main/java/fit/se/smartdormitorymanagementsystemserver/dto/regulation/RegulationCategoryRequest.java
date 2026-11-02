package fit.se.smartdormitorymanagementsystemserver.dto.regulation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Tên và thứ tự hiển thị của danh mục nội quy. */
public record RegulationCategoryRequest(
        @NotBlank @Size(max = 120) String name,
        Integer displayOrder) {}
