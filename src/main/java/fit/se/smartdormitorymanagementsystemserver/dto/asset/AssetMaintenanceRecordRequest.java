package fit.se.smartdormitorymanagementsystemserver.dto.asset;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Thông tin một lần bảo trì tài sản cần ghi. */
public record AssetMaintenanceRecordRequest(
        @NotNull(message = "maintenanceDate không được để trống") LocalDate maintenanceDate,
        String description,
        @DecimalMin(value = "0", message = "cost phải >= 0") BigDecimal cost,
        String performedBy) {}
