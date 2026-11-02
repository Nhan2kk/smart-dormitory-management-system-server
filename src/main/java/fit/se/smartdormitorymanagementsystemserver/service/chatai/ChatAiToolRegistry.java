package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Danh mục công cụ Chat AI và luật phân quyền (vai trò + quyền + nguồn dữ liệu được bật). */
@Component
public class ChatAiToolRegistry {
    private final List<ChatAiTool> tools;

    /** Danh sách công cụ sắp theo tên; báo lỗi khi khởi động nếu trùng tên. */
    public ChatAiToolRegistry(List<ChatAiTool> tools) {
        this.tools = tools.stream().sorted(Comparator.comparing(ChatAiTool::name)).toList();
        long distinct = tools.stream().map(ChatAiTool::name).distinct().count();
        if (distinct != tools.size()) {
            throw new IllegalStateException("Tên công cụ Chat AI bị trùng");
        }
    }

    /** Công cụ người hỏi được dùng; chỉ những công cụ này được khai báo cho model. */
    public List<ChatAiTool> availableFor(ChatAiCaller caller, ChatAiConfiguration configuration) {
        return tools.stream()
                .filter(tool -> isPermitted(tool, caller))
                .filter(tool -> isSourceEnabled(tool, caller, configuration))
                .toList();
    }

    /** Công cụ theo tên. */
    public Optional<ChatAiTool> find(String name) {
        return tools.stream().filter(tool -> tool.name().equals(name)).findFirst();
    }

    /** Người hỏi có được dùng công cụ không (đúng vai trò và có quyền cần thiết). */
    public boolean isPermitted(ChatAiTool tool, ChatAiCaller caller) {
        if (caller == null || caller.role() == null || !tool.allowedRoles().contains(caller.role())) {
            return false;
        }
        if (caller.role() == UserRole.ADMIN || tool.requiredAuthorities().isEmpty()) {
            return true;
        }
        return tool.requiredAuthorities().stream().anyMatch(caller.authorities()::contains);
    }

    /** Khai báo công cụ (tên, mô tả, JSON Schema tham số) gửi model. */
    public Map<String, Object> declaration(ChatAiTool tool) {
        Map<String, Object> properties = new LinkedHashMap<>();
        tool.parameters().forEach(parameter -> properties.put(parameter.name(), parameter.toJsonSchema()));
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        List<String> required = tool.parameters().stream()
                .filter(ChatAiToolParameter::required)
                .map(ChatAiToolParameter::name)
                .toList();
        if (!required.isEmpty()) schema.put("required", required);
        schema.put("additionalProperties", false);

        Map<String, Object> declaration = new LinkedHashMap<>();
        declaration.put("name", tool.name());
        declaration.put("description", tool.description());
        declaration.put("parameters", schema);
        return declaration;
    }

    /** Khai báo công cụ với mô tả riêng cho người hỏi. */
    public Map<String, Object> declaration(ChatAiTool tool, ChatAiCaller caller, ChatAiConfiguration configuration) {
        var result = declaration(tool);
        result.put("description", tool.descriptionFor(caller, configuration));
        return result;
    }

    /** Công cụ dùng được khi cả nguồn cha theo vai trò (cá nhân/quản lý) lẫn nguồn riêng của công cụ đều bật. */
    private static boolean isSourceEnabled(ChatAiTool tool, ChatAiCaller caller, ChatAiConfiguration configuration) {
        String parent = caller.role() == UserRole.STUDENT
                ? ChatAiDataSources.PERSONAL_DATA
                : ChatAiDataSources.MANAGEMENT_DATA;
        String source = tool.dataSourceId();
        if (source == null && tool.scope() != null) source = tool.scope().dataSourceId();
        return source != null && enabled(parent, configuration) && enabled(source, configuration);
    }

    /** Nguồn chưa có trong cấu hình đã lưu (thêm sau) mặc định được bật. */
    public static boolean enabled(String id, ChatAiConfiguration configuration) {
        if (id == null) return false;
        return configuration.getDataSources().stream()
                .filter(source -> id.equals(source.getId()))
                .findFirst()
                .map(source -> source.isEnabled())
                .orElse(true);
    }
}
