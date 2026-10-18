package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Một tham số công cụ. Chỉ có bốn kiểu an toàn: danh sách giá trị cố định, chuỗi ngắn, tháng
 * (YYYY-MM) và ngày (YYYY-MM-DD). Không có kiểu "mã sinh viên" hay "mã người dùng".
 */
public record ChatAiToolParameter(
        String name, Type type, String description, List<String> allowedValues, int maxLength, boolean required) {

    public enum Type { ENUM, TEXT, MONTH, DATE }

    public static ChatAiToolParameter oneOf(String name, String description, List<String> values) {
        return new ChatAiToolParameter(name, Type.ENUM, description, List.copyOf(values), 0, false);
    }

    public static ChatAiToolParameter text(String name, String description, int maxLength, boolean required) {
        return new ChatAiToolParameter(name, Type.TEXT, description, List.of(), maxLength, required);
    }

    public static ChatAiToolParameter month(String name, String description) {
        return new ChatAiToolParameter(name, Type.MONTH, description, List.of(), 7, false);
    }

    public static ChatAiToolParameter date(String name, String description) {
        return new ChatAiToolParameter(name, Type.DATE, description, List.of(), 10, false);
    }

    /** Mô tả JSON Schema gửi cho model. */
    Map<String, Object> toJsonSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "string");
        schema.put("description", description);
        switch (type) {
            case ENUM -> schema.put("enum", allowedValues);
            case TEXT -> schema.put("maxLength", maxLength);
            case MONTH -> schema.put("pattern", "^\\d{4}-\\d{2}$");
            case DATE -> schema.put("pattern", "^\\d{4}-\\d{2}-\\d{2}$");
        }
        return schema;
    }
}
