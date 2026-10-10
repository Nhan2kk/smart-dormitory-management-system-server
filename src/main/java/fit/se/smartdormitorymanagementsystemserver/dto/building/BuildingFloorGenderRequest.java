package fit.se.smartdormitorymanagementsystemserver.dto.building;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/** Chỉnh phân khu giới tính cho các tầng của 1 tòa (màn quản lý tòa). */
public record BuildingFloorGenderRequest(
        @NotBlank(message = "buildingId không được để trống") String buildingId,
        @NotEmpty(message = "floors không được để trống") List<@Valid FloorGender> floors) {

    /** gender: "male" | "female" | "none" (bỏ phân khu). */
    public record FloorGender(
            @NotBlank(message = "floorId không được để trống") String floorId, String gender) {}
}
