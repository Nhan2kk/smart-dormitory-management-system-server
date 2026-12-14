package fit.se.smartdormitorymanagementsystemserver.dto.residency;

/** Bộ lọc hồ sơ lưu trú; schoolYear dạng "2023-2024", bỏ trống hoặc "all" = mọi niên khóa; stayTermId: kỳ lưu trú theo ngày hiệu lực, bỏ trống/"all" = mọi kỳ. */
public record ResidencyRecordSearchRequest(Integer page, Integer size, String studentId, String keyword, String recordType, String schoolYear, String stayTermId, String sortBy, String sortDirection) {
    public ResidencyRecordSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 10 : size;
    }

    /** Body rỗng: dùng giá trị mặc định như query string của GET trước đây. */
    public static ResidencyRecordSearchRequest defaults() {
        return new ResidencyRecordSearchRequest(null, null, null, null, null, null, null, null, null);
    }
}
