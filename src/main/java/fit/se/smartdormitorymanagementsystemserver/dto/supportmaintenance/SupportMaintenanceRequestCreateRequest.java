package fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

public record SupportMaintenanceRequestCreateRequest(
        @NotBlank(message = "issueType không được để trống") String issueType,
        @NotBlank(message = "issueLocation không được để trống") String issueLocation,
        @NotBlank(message = "priority không được để trống") String priority,
        @NotBlank(message = "title không được để trống") String title,
        @NotBlank(message = "description không được để trống") String description,
        List<String> attachmentIds) {}
