package fit.se.smartdormitorymanagementsystemserver.dto.room;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record RoomRequest(
        @NotBlank(message = "code không được để trống") String code,
        @NotBlank(message = "buildingId không được để trống") String buildingId,
        @NotBlank(message = "floorId không được để trống") String floorId,
        String type,
        @DecimalMin(value = "0", message = "area phải >= 0") @Digits(integer = 8, fraction = 2) BigDecimal area,
        @Min(value = 1, message = "capacity phải >= 1")
        @Max(100)
                Integer capacity,
        Boolean hasBunkBeds,
        String status,
        @DecimalMin(value = "0", message = "price phải >= 0") BigDecimal price,
        String notes,
        String roomTypeId) {
    public RoomRequest(String code, String buildingId, String floorId, String type, BigDecimal area,
            Integer capacity, boolean hasBunkBeds, String status, BigDecimal price, String notes) {
        this(code, buildingId, floorId, type, area, capacity, hasBunkBeds, status, price, notes, null);
    }
}
