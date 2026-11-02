package fit.se.smartdormitorymanagementsystemserver.dto.checkin;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

/** Tình trạng một tài sản sinh viên ghi khi nhận phòng. */
public record AssetEvaluationUpdateRequest(
        @NotBlank(message = "status không được để trống") String status,
        String issueType,
        String note,
        List<String> evidenceAttachmentIds) {}
