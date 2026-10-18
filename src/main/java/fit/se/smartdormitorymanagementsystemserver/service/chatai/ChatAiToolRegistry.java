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
                .filter(tool -> isSourceEnabled(tool, configuration))
                .toList();
    }

    public Optional<ChatAiTool> find(String name) {
        return tools.stream().filter(tool -> tool.name().equals(name)).findFirst();
    }

    public boolean isPermitted(ChatAiTool tool, ChatAiCaller caller) {
        if (caller == null || caller.role() == null || !tool.allowedRoles().contains(caller.role())) {
            return false;
        }
        if (caller.role() == UserRole.ADMIN || tool.requiredAuthorities().isEmpty()) {
            return true;
        }
        return tool.requiredAuthorities().stream().anyMatch(caller.authorities()::contains);
    }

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

    private static boolean isSourceEnabled(ChatAiTool tool, ChatAiConfiguration configuration) {
        return configuration.getDataSources().stream()
                .filter(source -> tool.scope().dataSourceId().equals(source.getId()))
                .findFirst()
                .map(source -> source.isEnabled())
                .orElse(true);
    }
}
