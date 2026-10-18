package fit.se.smartdormitorymanagementsystemserver.service.chatai;

/** Mã nguồn dữ liệu Chat AI cho phần tra cứu dữ liệu nghiệp vụ (bật/tắt ở trang cấu hình). */
public final class ChatAiDataSources {
    private ChatAiDataSources() {}

    /** Dữ liệu cá nhân của chính sinh viên đang hỏi. */
    public static final String PERSONAL_DATA = "personal_data";
    /** Số liệu quản lý cho quản trị viên và nhân viên, giới hạn theo quyền. */
    public static final String MANAGEMENT_DATA = "management_data";
}
