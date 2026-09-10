package fit.se.smartdormitorymanagementsystemserver.dto.checkin;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

public record AssetEvaluationUpdateRequest(
        @NotBlank(message = "status không được để trống") String status,
        String issueType,
        String note,
        List<String> evidenceAttachmentIds) {}
