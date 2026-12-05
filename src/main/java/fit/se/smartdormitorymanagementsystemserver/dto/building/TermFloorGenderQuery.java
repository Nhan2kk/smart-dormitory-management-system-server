package fit.se.smartdormitorymanagementsystemserver.dto.building;

import jakarta.validation.constraints.NotBlank;

/** Xem giới tính các tầng của 1 tòa trong 1 kỳ lưu trú. */
public record TermFloorGenderQuery(
        @NotBlank(message = "stayTermId không được để trống") String stayTermId,
        @NotBlank(message = "buildingId không được để trống") String buildingId) {}
