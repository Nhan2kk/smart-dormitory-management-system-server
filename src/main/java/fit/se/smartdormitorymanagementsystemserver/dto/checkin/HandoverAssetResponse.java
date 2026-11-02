package fit.se.smartdormitorymanagementsystemserver.dto.checkin;

import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.models.Asset;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInAssetEvaluation;
import java.util.List;

/** Một tài sản trong biên bản bàn giao và kết quả kiểm tra. */
public record HandoverAssetResponse(
        String id,
        String name,
        String category,
        int quantity,
        String status,
        String note,
        String issueType,
        List<AttachmentSummaryResponse> evidence) {

    /** Tạo dữ liệu trả về từ entity. */
    public static HandoverAssetResponse from(
            CheckInAssetEvaluation evaluation, List<AttachmentSummaryResponse> evidence) {
        Asset asset = evaluation.getAsset();
        return new HandoverAssetResponse(
                asset.getId(),
                asset.getName(),
                asset.getType(),
                1,
                evaluation.getStatus().name().toLowerCase(),
                evaluation.getNote(),
                evaluation.getIssueType() != null ? evaluation.getIssueType().toWireValue() : null,
                evidence);
    }
}
