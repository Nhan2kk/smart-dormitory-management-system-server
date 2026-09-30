package fit.se.smartdormitorymanagementsystemserver.dto.room;

import jakarta.validation.constraints.NotBlank;

public record BedStatusChangeRequest(
        @NotBlank String roomId,
        @NotBlank String bedId,
        @NotBlank String status,
        String studentId) {}
