package fit.se.smartdormitorymanagementsystemserver.dto.building;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Thông tin tòa nhà khi thêm/sửa. */
public record BuildingRequest(
        @NotBlank(message = "name không được để trống") String name,
        String status,
        @NotNull(message = "baseRoomPrice không được để trống")
                @DecimalMin(value = "0", message = "baseRoomPrice phải >= 0")
                BigDecimal baseRoomPrice,
        /** "male" | "female" (áp cho mọi tầng) | "by_floor" (phân khu theo từng tầng) | null (giữ nguyên). */
        String gender) {}
