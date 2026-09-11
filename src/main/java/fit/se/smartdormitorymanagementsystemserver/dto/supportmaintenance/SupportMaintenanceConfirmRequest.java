package fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance;

import java.util.List;

public record SupportMaintenanceConfirmRequest(String result, String note, List<String> attachmentIds) {}
