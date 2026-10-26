package fit.se.smartdormitorymanagementsystemserver.dto.registration;

/** Bộ lọc danh sách đơn đăng ký (quản lý). */
public record RegistrationSearchRequest(Integer page, Integer size, String status) {
    public RegistrationSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 10 : size;
    }

    /** Body rỗng: dùng giá trị mặc định như query string của GET trước đây. */
    public static RegistrationSearchRequest defaults() {
        return new RegistrationSearchRequest(null, null, null);
    }
}
