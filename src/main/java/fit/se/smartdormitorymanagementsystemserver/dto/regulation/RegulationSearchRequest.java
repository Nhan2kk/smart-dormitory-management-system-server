package fit.se.smartdormitorymanagementsystemserver.dto.regulation;

import fit.se.smartdormitorymanagementsystemserver.enums.RegulationStatus;

/** Bộ lọc danh sách văn bản nội quy. */
public record RegulationSearchRequest(
        Integer page,
        Integer size,
        String keyword,
        String categoryId,
        RegulationStatus status,
        String sortBy,
        String sortDirection) {
    public RegulationSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 10 : size;
    }

    /** Body rỗng: dùng giá trị mặc định như query string của GET trước đây. */
    public static RegulationSearchRequest defaults() {
        return new RegulationSearchRequest(null, null, null, null, null, null, null);
    }
}
