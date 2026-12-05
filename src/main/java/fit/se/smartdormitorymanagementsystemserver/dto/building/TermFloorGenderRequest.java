package fit.se.smartdormitorymanagementsystemserver.dto.building;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/** Đặt giới tính các tầng của 1 tòa cho 1 kỳ lưu trú chưa bắt đầu. */
public record TermFloorGenderRequest(
        @NotBlank(message = "stayTermId không được để trống") String stayTermId,
        @NotBlank(message = "buildingId không được để trống") String buildingId,
        @NotEmpty(message = "floors không được để trống") List<@Valid FloorGender> floors) {

    /** gender: "male" | "female" | "none" (kỳ đó không phân khu) | "default" (theo giới tính mặc định của tầng). */
    public record FloorGender(
            @NotBlank(message = "floorId không được để trống") String floorId, String gender) {}
}
