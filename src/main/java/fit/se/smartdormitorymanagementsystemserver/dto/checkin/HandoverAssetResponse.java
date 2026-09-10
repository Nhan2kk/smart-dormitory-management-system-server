package fit.se.smartdormitorymanagementsystemserver.dto.checkin;

import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.models.Asset;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInAssetEvaluation;
import java.util.List;

public record HandoverAssetResponse(
        String id,
        String name,
        String category,
        int quantity,
        String status,
        String note,
        String issueType,
        List<AttachmentSummaryResponse> evidence) {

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
