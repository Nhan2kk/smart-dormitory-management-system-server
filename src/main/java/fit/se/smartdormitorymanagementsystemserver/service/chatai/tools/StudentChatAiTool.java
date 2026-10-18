package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolScope;
import java.util.Set;

/**
 * Công cụ dữ liệu cá nhân của sinh viên. Không công cụ nào nhận mã sinh viên: service nghiệp vụ
 * luôn tự lấy sinh viên từ phiên đăng nhập hiện tại.
 */
abstract class StudentChatAiTool implements ChatAiTool {
    protected static final String SCOPE = ChatAiToolScope.PERSONAL.wireValue();

    protected final ChatAiDataShaper shaper;

    protected StudentChatAiTool(ChatAiDataShaper shaper) {
        this.shaper = shaper;
    }

    @Override
    public ChatAiToolScope scope() {
        return ChatAiToolScope.PERSONAL;
    }

    @Override
    public Set<UserRole> allowedRoles() {
        return Set.of(UserRole.STUDENT);
    }
}
