package fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout;

import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutAssetEvaluation;
import java.math.BigDecimal;
import java.util.List;

/** Kết quả kiểm tra một tài sản khi trả phòng. */
public record RoomCheckoutAssetEvaluationResponse(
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
    public static RoomCheckoutAssetEvaluationResponse from(
            RoomCheckoutAssetEvaluation evaluation, List<AttachmentSummaryResponse> evidence) {
        return new RoomCheckoutAssetEvaluationResponse(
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
