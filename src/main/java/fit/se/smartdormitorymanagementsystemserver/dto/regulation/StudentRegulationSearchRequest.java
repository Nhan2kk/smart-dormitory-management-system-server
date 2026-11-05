package fit.se.smartdormitorymanagementsystemserver.dto.regulation;

import org.springframework.data.domain.Sort;

/**
 * Bộ lọc văn bản nội quy phía sinh viên. sort: newest (mới cập nhật, mặc định), oldest (cũ nhất),
 * title (tên A–Z). Không có trạng thái: sinh viên luôn chỉ thấy văn bản đã công bố.
 */
public record StudentRegulationSearchRequest(
        Integer page, Integer size, String keyword, String categoryId, String sort) {
    public StudentRegulationSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 10 : size;
    }

    /** Body rỗng: trang đầu, 10 văn bản, mới cập nhật trước. */
    public static StudentRegulationSearchRequest defaults() {
        return new StudentRegulationSearchRequest(null, null, null, null, null);
    }

    /** Thứ tự sắp xếp tương ứng; giá trị lạ dùng mặc định. */
    public Sort toSort() {
        if ("oldest".equals(sort)) return Sort.by(Sort.Direction.ASC, "updatedAt");
        if ("title".equals(sort)) return Sort.by(Sort.Direction.ASC, "title");
        return Sort.by(Sort.Direction.DESC, "updatedAt");
    }
}
