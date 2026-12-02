package fit.se.smartdormitorymanagementsystemserver.service;

import java.util.Map;
import org.springframework.data.domain.Sort;

/** Tạo điều kiện sắp xếp an toàn cho danh sách cơ sở vật chất (chỉ các trường cho phép). */
final class FacilitySort {
    /** Lớp tiện ích, không tạo đối tượng. */
    private FacilitySort() {}

    /** Sắp xếp theo trường cho phép và chiều; không có thì mới nhất trước. */
    static Sort resolve(String sortBy, String direction, Map<String, String> allowed) {
        return ListSort.resolve(sortBy, direction, allowed, Sort.by(Sort.Direction.DESC, "createdAt"));
    }
}
