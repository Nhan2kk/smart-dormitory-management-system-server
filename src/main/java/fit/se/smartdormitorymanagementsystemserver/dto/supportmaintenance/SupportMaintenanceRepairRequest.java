package fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance;

import java.math.BigDecimal;

/** Kết quả sửa chữa: ghi chú, chi phí, bên chịu chi phí. */
public record SupportMaintenanceRepairRequest(String note, BigDecimal costAmount, String costResponsibility) {}
