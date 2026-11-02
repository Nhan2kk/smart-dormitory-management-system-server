package fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer;

import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.models.Asset;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Tài sản phòng cũ trong checklist kiểm tra của BQL — các field như AssetResponse, thêm
 * checkInBaseline: tình trạng sinh viên đã ghi nhận lúc nhận phòng (null nếu chưa có biên bản). */
public record AssetChecklistItemResponse(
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
        OffsetDateTime updatedAt,
        CheckInBaseline checkInBaseline) {

    /** Tình trạng tài sản ghi lúc nhận phòng để so sánh khi trả/chuyển. */
    public record CheckInBaseline(
            String status,
            String issueType,
            String note,
            List<AttachmentSummaryResponse> evidence,
            OffsetDateTime reportedAt) {}

    /** Tạo mục kiểm tra từ tài sản và tình trạng lúc nhận phòng. */
    public static AssetChecklistItemResponse from(Asset asset, CheckInBaseline checkInBaseline) {
        AssetResponse base = AssetResponse.from(asset);
        return new AssetChecklistItemResponse(
                base.id(),
                base.code(),
                base.name(),
                base.type(),
                base.buildingId(),
                base.buildingName(),
                base.floorId(),
                base.floorName(),
                base.roomId(),
                base.roomCode(),
                base.condition(),
                base.status(),
                base.inUseDate(),
                base.notes(),
                base.createdBy(),
                base.createdAt(),
                base.updatedBy(),
                base.updatedAt(),
                checkInBaseline);
    }
}
