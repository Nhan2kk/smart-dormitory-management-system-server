package fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance;

import java.util.List;

/** Sinh viên xác nhận kết quả sửa chữa (đạt/chưa đạt, ghi chú, ảnh). */
public record SupportMaintenanceConfirmRequest(String result, String note, List<String> attachmentIds) {}
