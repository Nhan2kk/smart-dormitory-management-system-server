package fit.se.smartdormitorymanagementsystemserver.dto.asset;

import fit.se.smartdormitorymanagementsystemserver.models.AssetMaintenanceRecord;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Một lần bảo trì tài sản. */
public record AssetMaintenanceRecordResponse(
        String id,
        String assetId,
        LocalDate maintenanceDate,
        String description,
        BigDecimal cost,
        String performedBy,
        OffsetDateTime createdAt) {

    /** Tạo dữ liệu trả về từ AssetMaintenanceRecord. */
    public static AssetMaintenanceRecordResponse from(AssetMaintenanceRecord record) {
        return new AssetMaintenanceRecordResponse(
                record.getId(),
                record.getAsset().getId(),
                record.getMaintenanceDate(),
                record.getDescription(),
                record.getCost(),
                record.getPerformedBy(),
                record.getCreatedAt());
    }
}
