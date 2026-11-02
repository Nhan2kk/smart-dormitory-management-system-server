package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolScope;
import java.util.List;
import java.util.Set;

/** Công cụ đọc thông tin công khai của KTX (bảng giá, biểu giá) cho mọi vai trò, không cần quyền riêng. */
abstract class PublicDataChatAiTool implements ChatAiTool {
    protected final ChatAiDataShaper shaper;
    protected final DatabaseQueryReader reader;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    protected PublicDataChatAiTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        this.shaper = shaper;
        this.reader = reader;
    }

    /** Nhóm công cụ: quản lý, sinh viên hay dữ liệu chung. */
    @Override
    public ChatAiToolScope scope() {
        return ChatAiToolScope.MANAGEMENT;
    }

    /** Nguồn dữ liệu (bật/tắt ở trang cấu hình chat AI) của công cụ. */
    @Override
    public String dataSourceId() {
        return ChatAiDataSources.FACILITY_DATA;
    }

    /** Vai trò được dùng công cụ. */
    @Override
    public Set<UserRole> allowedRoles() {
        return Set.of(UserRole.ADMIN, UserRole.EMPLOYEE, UserRole.STUDENT);
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of();
    }

    /** Khóa câu hỏi gợi ý hiển thị ở màn chat khi người dùng có công cụ này. */
    @Override
    public List<String> suggestionKeys() {
        return List.of("chatDatabase.questions." + name());
    }
}
