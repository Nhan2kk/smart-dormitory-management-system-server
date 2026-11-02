package fit.se.smartdormitorymanagementsystemserver.dto.room;

import jakarta.validation.constraints.NotBlank;

/** Trạng thái mới của giường. */
public record BedUpdateRequest(@NotBlank(message = "status không được để trống") String status, String studentId) {}
