package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import java.util.List;
import java.util.Set;

/**
 * Một công cụ chỉ đọc mà trợ lý AI được đề nghị gọi. Quyền dùng công cụ được Spring Boot kiểm
 * tra ở {@link ChatAiToolRegistry} (khi khai báo cho model) và lại ở {@link ChatAiToolExecutor}
 * (mỗi lần thực thi). Công cụ của sinh viên luôn lấy dữ liệu theo người đang đăng nhập.
 */
public interface ChatAiTool {
    /** Tên ổn định gửi cho model, dạng snake_case tiếng Việt không dấu. */
    String name();

    String description();

    ChatAiToolScope scope();

    Set<UserRole> allowedRoles();

    /** Cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). Rỗng: chỉ cần đúng vai trò. */
    Set<String> requiredAuthorities();

    default List<ChatAiToolParameter> parameters() {
        return List.of();
    }

    /** Khóa i18n câu hỏi gợi ý ở màn chat khi người dùng có công cụ này. */
    default List<String> suggestionKeys() {
        return List.of();
    }

    ChatAiToolOutput execute(ChatAiToolArguments arguments);
}
