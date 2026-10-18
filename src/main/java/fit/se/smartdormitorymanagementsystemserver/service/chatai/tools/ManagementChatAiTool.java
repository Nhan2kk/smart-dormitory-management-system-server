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

    protected ManagementChatAiTool(ChatAiDataShaper shaper) {
        this.shaper = shaper;
    }

    @Override
    public ChatAiToolScope scope() {
        return ChatAiToolScope.MANAGEMENT;
    }

    @Override
    public Set<UserRole> allowedRoles() {
        return Set.of(UserRole.ADMIN, UserRole.EMPLOYEE);
    }
}
