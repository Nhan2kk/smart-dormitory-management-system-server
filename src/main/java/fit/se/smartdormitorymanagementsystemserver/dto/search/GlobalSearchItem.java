package fit.se.smartdormitorymanagementsystemserver.dto.search;

/**
 * Một kết quả tìm kiếm nhanh; frontend tự dựng nhãn hiển thị và đường dẫn theo nhóm.
 *
 * @param id       mã định danh để mở chi tiết
 * @param title    dòng chính (tên, mã)
 * @param subtitle dòng phụ (mã, phòng, tòa...), đã ghép sẵn bằng dấu " · "
 * @param status   trạng thái gốc (enum) để frontend dịch thành nhãn, có thể null
 * @param amount   số tiền (VNĐ) với nhóm thanh toán, null với nhóm khác
 */
public record GlobalSearchItem(String id, String title, String subtitle, String status, Long amount) {}
