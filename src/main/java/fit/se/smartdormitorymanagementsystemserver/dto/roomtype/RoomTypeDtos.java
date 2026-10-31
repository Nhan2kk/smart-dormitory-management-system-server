package fit.se.smartdormitorymanagementsystemserver.dto.roomtype;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Request/response của loại phòng và điều chỉnh giá. */
public final class RoomTypeDtos {
    private RoomTypeDtos() {}

    /** Giá chỉ dùng khi tạo mới; đổi giá loại đã có phải qua {@link PriceRequest}. */
    public record Request(
            @NotBlank @Size(max = 30) String code,
            @NotBlank @Size(max = 100) String name,
            @Min(1) @Max(100) int capacity,
            boolean hasBunkBeds,
            @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal monthlyPrice,
            String description,
            @Pattern(regexp = "(?i)ACTIVE|INACTIVE") String status) {}

    public record Search(@Min(0) int page, @Min(1) @Max(100) int size, String keyword, String status) {}

    public record Response(
            String id,
            String code,
            String name,
            int capacity,
            boolean hasBunkBeds,
            BigDecimal monthlyPrice,
            String description,
            String status,
            long roomCount,
            long occupiedBeds) {}

    public record PriceRequest(
            @NotBlank String roomTypeId,
            @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal newPrice,
            @NotNull LocalDate effectiveFrom,
            @NotBlank String reason) {}

    public record Preview(
            long affectedRooms,
            long occupiedRooms,
            long pendingRegistrations,
            long pendingTransferRequests,
            BigDecimal oldPrice,
            BigDecimal newPrice) {}

    public record History(
            String id,
            String roomTypeId,
            String roomTypeName,
            BigDecimal oldPrice,
            BigDecimal newPrice,
            LocalDate effectiveFrom,
            String status,
            String reason,
            Integer affectedRooms,
            String changedBy,
            OffsetDateTime createdAt,
            OffsetDateTime appliedAt) {}
}
