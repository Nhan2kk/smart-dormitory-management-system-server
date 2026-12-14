package fit.se.smartdormitorymanagementsystemserver.dto.bill;

/** Bộ lọc danh sách hóa đơn (quản lý); stayTermId: kỳ lưu trú theo ngày tạo, bỏ trống/"all" = mọi kỳ. */
public record BillSearchRequest(
        Integer page,
        Integer size,
        String studentId,
        String status,
        String billType,
        String keyword,
        String stayTermId,
        String sortBy,
        String sortDirection) {
    public BillSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 10 : size;
    }

    /** Body rỗng: dùng giá trị mặc định như query string của GET trước đây. */
    public static BillSearchRequest defaults() {
        return new BillSearchRequest(null, null, null, null, null, null, null, null, null);
    }
}
