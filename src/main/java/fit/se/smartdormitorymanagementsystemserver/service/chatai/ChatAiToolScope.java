package fit.se.smartdormitorymanagementsystemserver.service.chatai;

/** Nhóm công cụ: dữ liệu cá nhân (sinh viên) hoặc số liệu quản lý (quản trị viên, nhân viên). */
public enum ChatAiToolScope {
    PERSONAL(ChatAiDataSources.PERSONAL_DATA),
    MANAGEMENT(ChatAiDataSources.MANAGEMENT_DATA);

    private final String dataSourceId;

    /** Nhóm công cụ gắn với nguồn dữ liệu bật/tắt được. */
    ChatAiToolScope(String dataSourceId) {
        this.dataSourceId = dataSourceId;
    }

    /** Nguồn dữ liệu của nhóm. */
    public String dataSourceId() {
        return dataSourceId;
    }

    /** Tên nhóm gửi qua API (chữ thường). */
    public String wireValue() {
        return name().toLowerCase();
    }
}
