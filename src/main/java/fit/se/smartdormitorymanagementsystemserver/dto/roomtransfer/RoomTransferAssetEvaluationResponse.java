package fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer;

import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferAssetEvaluation;
import java.math.BigDecimal;
import java.util.List;

/** Kết quả kiểm tra một tài sản khi chuyển phòng. */
public record RoomTransferAssetEvaluationResponse(
        String assetId,
        String assetCode,
        String assetName,
        String status,
        String issueType,
        String note,
        List<AttachmentSummaryResponse> evidence,
        BigDecimal costAmount,
        String costResponsibility) {

    /** Tạo dữ liệu trả về từ entity. */
    public static RoomTransferAssetEvaluationResponse from(
            RoomTransferAssetEvaluation evaluation, List<AttachmentSummaryResponse> evidence) {
        return new RoomTransferAssetEvaluationResponse(
                evaluation.getAsset().getId(),
                evaluation.getAsset().getCode(),
                evaluation.getAsset().getName(),
                evaluation.getStatus().name().toLowerCase(),
                evaluation.getIssueType() != null ? evaluation.getIssueType().toWireValue() : null,
                evaluation.getNote(),
                evidence,
                evaluation.getCostAmount(),
                evaluation.getCostResponsibility() != null
                        ? evaluation.getCostResponsibility().toWireValue()
                        : null);
    }
}
