package fit.se.smartdormitorymanagementsystemserver.dto.room;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Thông tin phòng khi thêm/sửa. */
public record RoomRequest(
        @NotBlank(message = "code không được để trống") String code,
        @NotBlank(message = "buildingId không được để trống") String buildingId,
        @NotBlank(message = "floorId không được để trống") String floorId,
        String type,
        @DecimalMin(value = "0", message = "area phải >= 0") BigDecimal area,
        @NotNull(message = "capacity không được để trống")
                @Min(value = 1, message = "capacity phải >= 1")
                Integer capacity,
        boolean hasBunkBeds,
        String status,
        @DecimalMin(value = "0", message = "price phải >= 0") BigDecimal price,
        String notes) {}
