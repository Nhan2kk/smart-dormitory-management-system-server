package fit.se.smartdormitorymanagementsystemserver.dto.residency;

/**
 * Số hồ sơ lưu trú theo loại, với cùng bộ lọc của màn danh sách.
 *
 * @param all tổng mọi loại
 * @param created hồ sơ vào ở mới
 * @param roomTransfer hồ sơ chuyển phòng
 * @param checkout hồ sơ trả phòng
 */
public record ResidencyRecordSummary(long all, long created, long roomTransfer, long checkout) {}
