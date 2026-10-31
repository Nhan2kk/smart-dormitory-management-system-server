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

    protected PublicDataChatAiTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        this.shaper = shaper;
        this.reader = reader;
    }

    @Override
    public ChatAiToolScope scope() {
        return ChatAiToolScope.MANAGEMENT;
    }

    @Override
    public String dataSourceId() {
        return ChatAiDataSources.FACILITY_DATA;
    }

    @Override
    public Set<UserRole> allowedRoles() {
        return Set.of(UserRole.ADMIN, UserRole.EMPLOYEE, UserRole.STUDENT);
    }

    @Override
    public Set<String> requiredAuthorities() {
        return Set.of();
    }

    @Override
    public List<String> suggestionKeys() {
        return List.of("chatDatabase.questions." + name());
    }
}
