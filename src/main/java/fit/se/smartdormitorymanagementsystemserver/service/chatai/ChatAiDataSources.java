package fit.se.smartdormitorymanagementsystemserver.service.chatai;

/** Mã nguồn dữ liệu Chat AI cho phần tra cứu dữ liệu nghiệp vụ (bật/tắt ở trang cấu hình). */
public final class ChatAiDataSources {
    /** Lớp hằng số, không tạo đối tượng. */
    private ChatAiDataSources() {}

    /** Dữ liệu cá nhân của chính sinh viên đang hỏi. */
    public static final String PERSONAL_DATA = "personal_data";
    /** Số liệu quản lý cho quản trị viên và nhân viên, giới hạn theo quyền. */
    public static final String MANAGEMENT_DATA = "management_data";
    /** Cơ sở vật chất: phòng, giường, tài sản, bảng giá. */
    public static final String FACILITY_DATA = "facility_data";
    /** Hồ sơ nhân viên (chỉ quản trị viên). */
    public static final String STAFF_DATA = "staff_data";
    /** Tra cứu có cấu trúc trên danh mục thực thể được phép. */
    public static final String STRUCTURED_QUERY = "structured_query";
    /** Quy định/thời hạn đang cấu hình: lịch chốt và hạn đóng điện nước, đợt đăng ký, hạn thanh toán. */
    public static final String POLICY_DATA = "policy_data";
}
