package fit.se.smartdormitorymanagementsystemserver.dto.bill;

/** Bộ lọc danh sách hóa đơn của sinh viên đang đăng nhập. */
public record StudentBillSearchRequest(Integer page, Integer size, String status) {
    public StudentBillSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 10 : size;
    }

    /** Body rỗng: dùng giá trị mặc định như query string của GET trước đây. */
    public static StudentBillSearchRequest defaults() {
        return new StudentBillSearchRequest(null, null, null);
    }
}
