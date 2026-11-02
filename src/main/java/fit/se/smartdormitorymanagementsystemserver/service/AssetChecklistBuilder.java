package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.AssetChecklistItemResponse;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInAssetEvaluation;
import fit.se.smartdormitorymanagementsystemserver.repository.AssetRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInAssetEvaluationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInRecordRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Dựng checklist tài sản 1 phòng cho BQL kiểm tra (chuyển phòng / trả phòng), kèm tình trạng sinh viên đã
 * ghi nhận lúc nhận phòng (`checkInBaseline`) để không tính đền bù hư hỏng có từ trước. */
@Component
public class AssetChecklistBuilder {
    private final AssetRepository assetRepository;
    private final CheckInRecordRepository checkInRecordRepository;
    private final CheckInAssetEvaluationRepository checkInEvaluationRepository;
    private final AttachmentService attachmentService;

    /** Tạo bộ dựng danh sách kiểm tra tài sản khi trả/chuyển phòng. */
    public AssetChecklistBuilder(
            AssetRepository assetRepository,
            CheckInRecordRepository checkInRecordRepository,
            CheckInAssetEvaluationRepository checkInEvaluationRepository,
            AttachmentService attachmentService) {
        this.assetRepository = assetRepository;
        this.checkInRecordRepository = checkInRecordRepository;
        this.checkInEvaluationRepository = checkInEvaluationRepository;
        this.attachmentService = attachmentService;
    }

    /** Baseline lấy từ biên bản nhận phòng gần nhất của sinh viên tại chính phòng này (mọi type/status). */
    @Transactional(readOnly = true)
    public List<AssetChecklistItemResponse> build(String studentId, String roomId) {
        Map<String, CheckInAssetEvaluation> baselineByAssetId = checkInRecordRepository
                .findFirstByStudent_IdAndRoom_IdOrderByCreatedAtDesc(studentId, roomId)
                .map(record -> checkInEvaluationRepository.findByCheckInRecordId(record.getId()).stream()
                        .collect(Collectors.toMap(
                                evaluation -> evaluation.getAsset().getId(), evaluation -> evaluation, (x, y) -> x)))
                .orElseGet(HashMap::new);
        return assetRepository.findByRoom_Id(roomId).stream()
                .map(asset -> AssetChecklistItemResponse.from(asset, toBaseline(baselineByAssetId.get(asset.getId()))))
                .toList();
    }

    /** Tình trạng tài sản lúc nhận phòng (kèm ảnh) để so sánh. */
    private AssetChecklistItemResponse.CheckInBaseline toBaseline(CheckInAssetEvaluation evaluation) {
        if (evaluation == null) {
            return null;
        }
        return new AssetChecklistItemResponse.CheckInBaseline(
                evaluation.getStatus().name().toLowerCase(),
                evaluation.getIssueType() != null ? evaluation.getIssueType().toWireValue() : null,
                evaluation.getNote(),
                attachmentService.resolveSummaries(evaluation.getEvidenceAttachmentIds()),
                evaluation.getUpdatedAt());
    }
}
