package fit.se.smartdormitorymanagementsystemserver.service.chatai;

/** Nhóm công cụ: dữ liệu cá nhân (sinh viên) hoặc số liệu quản lý (quản trị viên, nhân viên). */
public enum ChatAiToolScope {
    PERSONAL(ChatAiDataSources.PERSONAL_DATA),
    MANAGEMENT(ChatAiDataSources.MANAGEMENT_DATA);

    private final String dataSourceId;

    ChatAiToolScope(String dataSourceId) {
        this.dataSourceId = dataSourceId;
    }

    public String dataSourceId() {
        return dataSourceId;
    }

    public String wireValue() {
        return name().toLowerCase();
    }
}
