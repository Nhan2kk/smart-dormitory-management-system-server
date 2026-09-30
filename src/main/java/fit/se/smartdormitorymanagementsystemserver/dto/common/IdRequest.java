package fit.se.smartdormitorymanagementsystemserver.dto.common;

import jakarta.validation.constraints.NotBlank;

public record IdRequest(@NotBlank String id) {}
