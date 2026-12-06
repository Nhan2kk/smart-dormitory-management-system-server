package fit.se.smartdormitorymanagementsystemserver.dto.search;

import java.util.List;

/**
 * Kết quả của một nhóm dữ liệu.
 *
 * @param type  khóa nhóm: students, rooms, receivables, roomTransfers, roomCheckouts, maintenance, iotDevices
 * @param total tổng số bản ghi khớp (để hiện "Xem tất cả")
 * @param items vài kết quả đầu
 */
public record GlobalSearchGroup(String type, long total, List<GlobalSearchItem> items) {}
