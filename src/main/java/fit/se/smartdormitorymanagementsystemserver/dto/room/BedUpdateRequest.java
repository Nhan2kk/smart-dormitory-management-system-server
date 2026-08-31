package fit.se.smartdormitorymanagementsystemserver.dto.room;

import jakarta.validation.constraints.NotBlank;

public record BedUpdateRequest(@NotBlank(message = "status không được để trống") String status, String studentId) {}
