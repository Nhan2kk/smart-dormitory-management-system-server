package fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance;

/** Bộ lọc danh sách yêu cầu hỗ trợ & bảo trì (quản lý); stayTermId: kỳ lưu trú theo ngày gửi, bỏ trống/"all" = mọi kỳ. */
public record SupportMaintenanceRequestSearchRequest(Integer page, Integer size, String keyword, String status, String priority, String issueType, String buildingId, String stayTermId, String sortBy, String sortDirection) {
    public SupportMaintenanceRequestSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 10 : size;
    }

    /** Body rỗng: dùng giá trị mặc định như query string của GET trước đây. */
    public static SupportMaintenanceRequestSearchRequest defaults() {
        return new SupportMaintenanceRequestSearchRequest(null, null, null, null, null, null, null, null, null, null);
    }
}
