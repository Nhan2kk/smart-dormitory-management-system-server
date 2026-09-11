package fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance;

import java.math.BigDecimal;

public record SupportMaintenanceRepairRequest(String note, BigDecimal costAmount, String costResponsibility) {}
