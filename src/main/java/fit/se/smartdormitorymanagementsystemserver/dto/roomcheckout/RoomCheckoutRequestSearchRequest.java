package fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout;

/** Bộ lọc danh sách yêu cầu trả phòng (quản lý); stayTermId: kỳ lưu trú theo ngày gửi, bỏ trống/"all" = mọi kỳ. */
public record RoomCheckoutRequestSearchRequest(Integer page, Integer size, String keyword, String status, String building, String room, String requestType, String stayTermId, String sortBy, String sortDirection) {
    public RoomCheckoutRequestSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 10 : size;
    }

    /** Body rỗng: dùng giá trị mặc định như query string của GET trước đây. */
    public static RoomCheckoutRequestSearchRequest defaults() {
        return new RoomCheckoutRequestSearchRequest(null, null, null, null, null, null, null, null, null, null);
    }
}
