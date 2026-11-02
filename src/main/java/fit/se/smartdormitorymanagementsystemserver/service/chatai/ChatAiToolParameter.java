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

    /** Kiểu tham số công cụ. */
    public enum Type { ENUM, TEXT, MONTH, DATE, QUERY }

    private static final int MAX_QUERY_LENGTH = 12000;

    /** Đối tượng truy vấn có cấu trúc của công cụ tra_cuu_du_lieu (không phải chuỗi SQL). */
    public static ChatAiToolParameter query() {
        return new ChatAiToolParameter(
                "query", Type.QUERY, "Truy vấn có cấu trúc trên danh mục được cấp quyền; không chứa SQL.",
                List.of(), MAX_QUERY_LENGTH, true);
    }

    /** Tham số chọn một trong các giá trị cho trước. */
    public static ChatAiToolParameter oneOf(String name, String description, List<String> values) {
        return new ChatAiToolParameter(name, Type.ENUM, description, List.copyOf(values), 0, false);
    }

    /** Tham số văn bản có độ dài tối đa. */
    public static ChatAiToolParameter text(String name, String description, int maxLength, boolean required) {
        return new ChatAiToolParameter(name, Type.TEXT, description, List.of(), maxLength, required);
    }

    /** Tham số tháng dạng yyyy-MM. */
    public static ChatAiToolParameter month(String name, String description) {
        return new ChatAiToolParameter(name, Type.MONTH, description, List.of(), 7, false);
    }

    /** Tham số ngày dạng yyyy-MM-dd. */
    public static ChatAiToolParameter date(String name, String description) {
        return new ChatAiToolParameter(name, Type.DATE, description, List.of(), 10, false);
    }

    /** Mô tả JSON Schema gửi cho model. */
    Map<String, Object> toJsonSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "string");
        schema.put("description", description);
        switch (type) {
            case QUERY -> {
                schema.put("type", "object");
                schema.put("properties", querySchemaProperties());
                schema.put("required", List.of("entity"));
                schema.put("additionalProperties", false);
            }
            case ENUM -> schema.put("enum", allowedValues);
            case TEXT -> schema.put("maxLength", maxLength);
            case MONTH -> schema.put("pattern", "^\\d{4}-\\d{2}$");
            case DATE -> schema.put("pattern", "^\\d{4}-\\d{2}-\\d{2}$");
        }
        return schema;
    }

    /** JSON Schema của truy vấn có cấu trúc gửi model. */
    private static Map<String, Object> querySchemaProperties() {
        Map<String, Object> filter = Map.of(
                "type", "object",
                "properties", Map.of(
                        "field", Map.of("type", "string"),
                        "op", Map.of("type", "string", "enum",
                                List.of("eq", "ne", "in", "contains", "gte", "lte", "between", "is_null")),
                        "value", Map.of("type", "string", "description",
                                "Giá trị dạng chuỗi; in/between dùng mảng JSON viết thành chuỗi, is_null dùng true/false.")),
                "required", List.of("field", "op", "value"));
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("entity", Map.of("type", "string"));
        properties.put("filters", Map.of("type", "array", "maxItems", 10, "items", filter));
        properties.put("aggregation", Map.of("type", "string", "enum", List.of("list", "count", "sum", "avg", "min", "max")));
        properties.put("field", Map.of("type", "string", "description", "Trường gộp số cho sum/avg/min/max."));
        properties.put("groupBy", Map.of("type", "string"));
        properties.put("sortBy", Map.of("type", "string"));
        properties.put("sortDir", Map.of("type", "string", "enum", List.of("asc", "desc")));
        properties.put("limit", Map.of("type", "integer", "minimum", 1, "maximum", 50));
        return properties;
    }
}
