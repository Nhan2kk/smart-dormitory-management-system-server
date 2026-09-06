package fit.se.smartdormitorymanagementsystemserver.dto.regulation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegulationCategoryRequest(
        @NotBlank @Size(max = 120) String name,
        Integer displayOrder) {}
