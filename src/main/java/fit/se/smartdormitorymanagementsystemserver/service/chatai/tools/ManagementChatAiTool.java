package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolScope;
import java.util.Set;

/** Công cụ số liệu quản lý cho quản trị viên và nhân viên (nhân viên cần đúng quyền chức năng). */
abstract class ManagementChatAiTool implements ChatAiTool {
    protected static final String SCOPE = ChatAiToolScope.MANAGEMENT.wireValue();

    protected final ChatAiDataShaper shaper;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    protected ManagementChatAiTool(ChatAiDataShaper shaper) {
        this.shaper = shaper;
    }

    /** Nhóm công cụ: quản lý, sinh viên hay dữ liệu chung. */
    @Override
    public ChatAiToolScope scope() {
        return ChatAiToolScope.MANAGEMENT;
    }

    /** Vai trò được dùng công cụ. */
    @Override
    public Set<UserRole> allowedRoles() {
        return Set.of(UserRole.ADMIN, UserRole.EMPLOYEE);
    }
}
