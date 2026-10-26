package fit.se.smartdormitorymanagementsystemserver.dto.common;

/** Phân trang cho API danh sách dạng POST; page/size mặc định 0/10 như query string cũ. */
public record PageQueryRequest(Integer page, Integer size) {
    public PageQueryRequest {
        page = page == null ? 0 : page;
        size = size == null ? 10 : size;
    }

    /** Body rỗng: dùng giá trị mặc định như query string của GET trước đây. */
    public static PageQueryRequest defaults() {
        return new PageQueryRequest(null, null);
    }
}
