package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.util.Map;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

/** Tạo điều kiện sắp xếp an toàn cho danh sách cơ sở vật chất (chỉ các trường cho phép). */
final class FacilitySort {
    /** Lớp tiện ích, không tạo đối tượng. */
    private FacilitySort() {}

    /** Sắp xếp theo trường cho phép và chiều; không có thì mới nhất trước. */
    static Sort resolve(String sortBy, String direction, Map<String, String> allowed) {
        if (sortBy == null || sortBy.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id"));
        }
        String property = allowed.get(sortBy);
        if (property == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cột sắp xếp không hợp lệ");
        }
        Sort.Direction sortDirection;
        try {
            sortDirection = Sort.Direction.fromString(direction == null ? "asc" : direction);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Chiều sắp xếp không hợp lệ");
        }
        return Sort.by(sortDirection, property).and(Sort.by("id"));
    }
}
