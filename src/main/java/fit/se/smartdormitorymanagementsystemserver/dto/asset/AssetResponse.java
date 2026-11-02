package fit.se.smartdormitorymanagementsystemserver.dto.asset;

import fit.se.smartdormitorymanagementsystemserver.models.Asset;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Thông tin tài sản kèm phòng đang đặt. */
public record AssetResponse(
        String id,
        String code,
        String name,
        String type,
        String buildingId,
        String buildingName,
        String floorId,
        String floorName,
        String roomId,
        String roomCode,
        String condition,
        String status,
        LocalDate inUseDate,
        String notes,
        String createdBy,
        OffsetDateTime createdAt,
        String updatedBy,
        OffsetDateTime updatedAt) {

    /** Tạo dữ liệu trả về từ Asset. */
    public static AssetResponse from(Asset asset) {
        return new AssetResponse(
                asset.getId(),
                asset.getCode(),
                asset.getName(),
                asset.getType(),
                asset.getBuilding() != null ? asset.getBuilding().getId() : null,
                asset.getBuilding() != null ? asset.getBuilding().getName() : null,
                asset.getFloor() != null ? asset.getFloor().getId() : null,
                asset.getFloor() != null ? asset.getFloor().getName() : null,
                asset.getRoom() != null ? asset.getRoom().getId() : null,
                asset.getRoom() != null ? asset.getRoom().getCode() : null,
                asset.getCondition().name().toLowerCase(),
                asset.getStatus().name().toLowerCase(),
                asset.getInUseDate(),
                asset.getNotes(),
                asset.getCreatedBy(),
                asset.getCreatedAt(),
                asset.getUpdatedBy(),
                asset.getUpdatedAt());
    }
}
