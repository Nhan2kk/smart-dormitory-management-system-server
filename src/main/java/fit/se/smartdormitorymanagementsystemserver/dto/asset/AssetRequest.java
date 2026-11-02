package fit.se.smartdormitorymanagementsystemserver.dto.asset;

import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;

/** Thông tin tài sản khi thêm/sửa. */
public record AssetRequest(
        @NotBlank(message = "code không được để trống") String code,
        @NotBlank(message = "name không được để trống") String name,
        @NotBlank(message = "type không được để trống") String type,
        String buildingId,
        String floorId,
        String roomId,
        String condition,
        String status,
        LocalDate inUseDate,
        String notes) {}
