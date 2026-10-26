package fit.se.smartdormitorymanagementsystemserver.dto.myrequests;

/** Bộ lọc danh sách yêu cầu của sinh viên (gộp các loại). */
public record StudentRequestSearchRequest(Integer page, Integer size, String kind, String keyword, String fromDate, String toDate) {
    public StudentRequestSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 10 : size;
    }

    /** Body rỗng: dùng giá trị mặc định như query string của GET trước đây. */
    public static StudentRequestSearchRequest defaults() {
        return new StudentRequestSearchRequest(null, null, null, null, null, null);
    }
}
