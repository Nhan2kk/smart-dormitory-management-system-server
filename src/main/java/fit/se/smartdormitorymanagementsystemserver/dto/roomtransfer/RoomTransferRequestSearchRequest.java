package fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer;

/** Bộ lọc danh sách yêu cầu chuyển phòng (quản lý). */
public record RoomTransferRequestSearchRequest(Integer page, Integer size, String keyword, String status, String currentBuilding, String desiredBuilding, String fromDate, String toDate, String sortBy, String sortDirection) {
    public RoomTransferRequestSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 10 : size;
    }

    /** Body rỗng: dùng giá trị mặc định như query string của GET trước đây. */
    public static RoomTransferRequestSearchRequest defaults() {
        return new RoomTransferRequestSearchRequest(null, null, null, null, null, null, null, null, null, null);
    }
}
