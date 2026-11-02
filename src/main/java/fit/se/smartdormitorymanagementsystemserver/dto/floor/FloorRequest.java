package fit.se.smartdormitorymanagementsystemserver.dto.floor;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

/** Thông tin tầng khi thêm/sửa. */
public record FloorRequest(
        @NotBlank(message = "name không được để trống") String name,
        String symbol,
        @NotBlank(message = "buildingId không được để trống") String buildingId,
        String status,
        String template,
        @DecimalMin(value = "0", message = "baseRoomPrice phải >= 0") BigDecimal baseRoomPrice,
        /** Không còn dùng: phân khu chỉ chỉnh qua POST /management/buildings/floor-genders; tầng thừa kế giới tính của tòa. */
        String gender) {}
