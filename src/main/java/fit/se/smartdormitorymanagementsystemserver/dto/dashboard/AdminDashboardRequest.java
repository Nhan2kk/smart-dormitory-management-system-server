package fit.se.smartdormitorymanagementsystemserver.dto.dashboard;

/**
 * Khoảng thời gian lọc dashboard, dạng {@code YYYY-MM-DD} theo giờ Việt Nam, tính cả hai đầu.
 * Bỏ trống thì mặc định từ đầu tháng hiện tại đến hôm nay.
 */
public record AdminDashboardRequest(String from, String to) {
}
