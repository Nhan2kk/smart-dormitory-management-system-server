package fit.se.smartdormitorymanagementsystemserver.service.chatai.query;

import java.util.List;

/** Truy vấn có cấu trúc đã parse từ tham số của model; chỉ hợp lệ sau khi qua {@link StructuredQueryValidator}. */
public record StructuredQuerySpec(
        String entity,
        List<Filter> filters,
        String aggregation,
        String field,
        String groupBy,
        String sortBy,
        String sortDir,
        int limit) {

    public static final int DEFAULT_LIMIT = 20;

    /** Một điều kiện lọc: trường, toán tử, giá trị. */
    public record Filter(String field, String op, Object value) {}

    /** Truy vấn liệt kê với bộ lọc và giới hạn mặc định. */
    public static StructuredQuerySpec list(String entity, List<Filter> filters) {
        return new StructuredQuerySpec(entity, filters, "list", null, null, null, "asc", DEFAULT_LIMIT);
    }
}
