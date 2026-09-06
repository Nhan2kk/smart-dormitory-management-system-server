package fit.se.smartdormitorymanagementsystemserver.dto.regulation;

import fit.se.smartdormitorymanagementsystemserver.enums.RegulationStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegulationUpdateRequest(
        @NotBlank @Size(max = 255) String title,
        @NotBlank String categoryId,
        @NotNull RegulationStatus status) {}
