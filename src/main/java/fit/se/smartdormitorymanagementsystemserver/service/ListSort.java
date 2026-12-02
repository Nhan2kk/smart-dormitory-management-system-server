package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.util.Map;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

/**
 * Sắp xếp an toàn cho mọi API danh sách: bảng web gửi {@code sortBy} (khóa cột) và
 * {@code sortDirection}; chỉ khóa có trong danh sách trắng mới được ánh xạ sang thuộc tính entity.
 */
public final class ListSort {
    /** Lớp tiện ích, không tạo đối tượng. */
    private ListSort() {}

    /**
     * Sắp xếp theo khóa cột cho phép và chiều {@code asc}/{@code desc}; không gửi khóa thì dùng
     * {@code defaultSort}. Luôn thêm {@code id} để thứ tự giữa các trang ổn định. Một khóa cột có
     * thể ánh xạ sang nhiều thuộc tính cách nhau bởi dấu phẩy (vd. {@code "building.name,room.code"}).
     */
    public static Sort resolve(String sortBy, String direction, Map<String, String> allowed, Sort defaultSort) {
        if (sortBy == null || sortBy.isBlank()) {
            return defaultSort.and(Sort.by("id"));
        }
        String property = allowed.get(sortBy);
        if (property == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cột sắp xếp không hợp lệ");
        }
        return Sort.by(direction(direction), property.split(",")).and(Sort.by("id"));
    }

    /** Chiều sắp xếp {@code asc}/{@code desc} (mặc định tăng dần); giá trị khác thì 400. */
    public static Sort.Direction direction(String direction) {
        try {
            return Sort.Direction.fromString(direction == null || direction.isBlank() ? "asc" : direction);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Chiều sắp xếp không hợp lệ");
        }
    }
}
