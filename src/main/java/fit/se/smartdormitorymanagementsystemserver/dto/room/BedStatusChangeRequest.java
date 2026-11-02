package fit.se.smartdormitorymanagementsystemserver.dto.room;

import jakarta.validation.constraints.NotBlank;

/** Đổi trạng thái một giường trong phòng. */
public record BedStatusChangeRequest(
        @NotBlank String roomId,
        @NotBlank String bedId,
        @NotBlank String status,
        String studentId) {}
