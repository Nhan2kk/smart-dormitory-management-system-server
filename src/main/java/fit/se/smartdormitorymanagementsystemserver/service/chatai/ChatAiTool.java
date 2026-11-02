package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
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

    /** Mô tả gửi model: công cụ làm gì, khi nào dùng, trả về gì. */
    String description();
    /** Mô tả gửi model cho riêng người hỏi (ví dụ kèm danh mục thực thể được phép); mặc định như {@link #description()}. */
    default String descriptionFor(ChatAiCaller caller, ChatAiConfiguration configuration) {
        return description();
    }

    /** Nguồn dữ liệu bật/tắt được ở trang cấu hình; mặc định theo nhóm công cụ. */
    default String dataSourceId() {
        return scope().dataSourceId();
    }

    /** Nhóm công cụ (quản lý, sinh viên, dữ liệu chung). */
    ChatAiToolScope scope();

    /** Vai trò được dùng công cụ. */
    Set<UserRole> allowedRoles();

    /** Cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). Rỗng: chỉ cần đúng vai trò. */
    Set<String> requiredAuthorities();

    /** Tham số model truyền khi gọi; mặc định không có. */
    default List<ChatAiToolParameter> parameters() {
        return List.of();
    }

    /** Khóa i18n câu hỏi gợi ý ở màn chat khi người dùng có công cụ này. */
    default List<String> suggestionKeys() {
        return List.of();
    }

    /** Thực thi công cụ với tham số đã kiểm tra; chỉ đọc dữ liệu. */
    ChatAiToolOutput execute(ChatAiToolArguments arguments);
}
