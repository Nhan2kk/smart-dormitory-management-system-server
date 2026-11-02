package fit.se.smartdormitorymanagementsystemserver.service.chatai.query;

import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCaller;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolException;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.ChatAiQueryableRegistry.FieldType;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.ChatAiQueryableRegistry.QueryableField;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQuerySpec.Filter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Parse và kiểm tra truy vấn có cấu trúc do model gửi. Mọi tên thực thể/trường/toán tử phải nằm trong danh mục
 * cho phép; lỗi trả về dưới dạng {@link ChatAiToolException} để model tự sửa tham số.
 */
@Component
public class StructuredQueryValidator {
    public static final int MAX_FILTERS = 10;
    public static final int MAX_LIMIT = 50;
    private static final int MAX_LIST_VALUES = 30;
    private static final int MAX_VALUE_LENGTH = 150;

    private static final Set<String> QUERY_KEYS =
            Set.of("entity", "filters", "aggregation", "field", "groupBy", "sortBy", "sortDir", "limit");
    private static final Set<String> FILTER_KEYS = Set.of("field", "op", "value");
    private static final Set<String> AGGREGATIONS = Set.of("list", "count", "sum", "avg", "min", "max");
    private static final Set<String> NUMERIC_AGGREGATIONS = Set.of("sum", "avg", "min", "max");
    private static final Set<String> OPERATORS =
            Set.of("eq", "ne", "in", "contains", "gte", "lte", "between", "is_null");
    private static final Set<String> LIST_OPERATORS = Set.of("in", "between");
    private static final Set<String> SORT_DIRECTIONS = Set.of("asc", "desc");
    private static final Set<String> BOOLEANS = Set.of("true", "false");

    private final ChatAiQueryableRegistry registry;
    private final ObjectMapper mapper;

    /** Tạo bộ kiểm tra truy vấn dùng danh mục thực thể. */
    public StructuredQueryValidator(ChatAiQueryableRegistry registry, ObjectMapper mapper) {
        this.registry = registry;
        this.mapper = mapper;
    }

    /** Đọc tham số "query" thô; chỉ kiểm tra cấu trúc, phần ngữ nghĩa kiểm ở {@link #validate}. */
    public StructuredQuerySpec parse(Map<?, ?> raw) {
        if (raw == null) throw error("Thiếu query");
        if (raw.keySet().stream().anyMatch(key -> !QUERY_KEYS.contains(String.valueOf(key)))) {
            throw error("Query chứa thuộc tính ngoài danh sách cho phép");
        }
        return new StructuredQuerySpec(
                text(raw, "entity", ""),
                parseFilters(raw.get("filters")),
                text(raw, "aggregation", "list"),
                nullable(raw, "field"),
                nullable(raw, "groupBy"),
                nullable(raw, "sortBy"),
                text(raw, "sortDir", "asc"),
                parseLimit(raw.get("limit")));
    }

    /** @return định nghĩa thực thể đã kiểm quyền cho người hỏi */
    public ChatAiQueryableRegistry.Entity validate(StructuredQuerySpec spec, ChatAiCaller caller) {
        ChatAiQueryableRegistry.Entity entity = registry.require(spec.entity(), caller);
        if (spec.limit() < 1 || spec.limit() > MAX_LIMIT) throw error("limit phải nằm trong 1–50");
        if (!AGGREGATIONS.contains(spec.aggregation())) throw error("Phép gộp không hợp lệ");
        if (!SORT_DIRECTIONS.contains(spec.sortDir())) throw error("Chiều sắp xếp không hợp lệ");
        if (spec.filters() == null || spec.filters().size() > MAX_FILTERS) throw error("Tối đa 10 bộ lọc");
        for (Filter filter : spec.filters()) {
            validateFilter(entity, filter);
        }
        validateGrouping(entity, spec);
        if (spec.field() != null && entity.field(spec.field()).sensitive()) {
            throw error("Không được chọn trường nhạy cảm");
        }
        if (NUMERIC_AGGREGATIONS.contains(spec.aggregation())) {
            if (spec.field() == null) throw error("Phép gộp cần field");
            FieldType type = entity.field(spec.field()).type();
            if (type != FieldType.NUMBER && type != FieldType.MONEY) {
                throw error("Chỉ gộp trường số/tiền được cho phép");
            }
        }
        return entity;
    }

    /** Trường lọc phải lọc được, không nhạy cảm; toán tử và giá trị hợp kiểu. */
    private void validateFilter(ChatAiQueryableRegistry.Entity entity, Filter filter) {
        QueryableField field = entity.field(filter.field());
        if (field.sensitive() || !field.filterable()) throw error("Không được lọc trường này");
        if (!OPERATORS.contains(filter.op())) throw error("Toán tử không hợp lệ");
        if ("contains".equals(filter.op()) && field.type() != FieldType.TEXT) {
            throw error("contains chỉ dùng cho văn bản");
        }
        if ("is_null".equals(filter.op())) {
            if (!BOOLEANS.contains(String.valueOf(filter.value()))) throw error("is_null cần true/false");
            return;
        }
        if (LIST_OPERATORS.contains(filter.op())) {
            boolean validList = filter.value() instanceof List<?> values
                    && !values.isEmpty()
                    && values.size() <= MAX_LIST_VALUES
                    && (!"between".equals(filter.op()) || values.size() == 2);
            if (!validList) throw error("Danh sách giá trị lọc không hợp lệ");
            for (Object value : (List<?>) filter.value()) {
                validateValue(field, value);
            }
            return;
        }
        validateValue(field, filter.value());
    }

    /** Trường nhóm và trường tổng hợp phải được phép. */
    private void validateGrouping(ChatAiQueryableRegistry.Entity entity, StructuredQuerySpec spec) {
        if (spec.groupBy() != null) {
            QueryableField group = entity.field(spec.groupBy());
            if (!group.groupable() || group.sensitive() || "list".equals(spec.aggregation())) {
                throw error("Trường hoặc phép gộp không hỗ trợ nhóm");
            }
        }
        if (spec.sortBy() != null && entity.field(spec.sortBy()).sensitive()) {
            throw error("Không được sắp xếp trường nhạy cảm");
        }
        if (spec.groupBy() != null && spec.sortBy() != null && !spec.sortBy().equals(spec.groupBy())) {
            throw error("Khi nhóm, chỉ sắp xếp theo trường groupBy");
        }
    }

    /** Giá trị lọc phải là giá trị đơn, đúng kiểu trường. */
    private static void validateValue(QueryableField field, Object value) {
        if (value == null || value instanceof Map<?, ?> || value instanceof List<?>) {
            throw error("Giá trị lọc không hợp lệ");
        }
        String text = value.toString();
        if (text.length() > MAX_VALUE_LENGTH) throw error("Giá trị lọc tối đa 150 ký tự");
        try {
            switch (field.type()) {
                case NUMBER, MONEY -> new BigDecimal(text);
                case BOOLEAN -> {
                    if (!BOOLEANS.contains(text)) throw new IllegalArgumentException();
                }
                case DATE -> {
                    if (text.length() == 10) LocalDate.parse(text);
                    else OffsetDateTime.parse(text);
                }
                default -> {
                    // Văn bản/enum: kiểm khi chuyển kiểu ở executor.
                }
            }
        } catch (RuntimeException e) {
            throw error("Giá trị sai kiểu cho trường " + field.name());
        }
    }

    /** Đọc danh sách bộ lọc từ JSON model gửi. */
    private List<Filter> parseFilters(Object input) {
        List<Filter> filters = new ArrayList<>();
        if (input == null) return filters;
        if (!(input instanceof List<?> rows) || rows.size() > MAX_FILTERS) throw error("Tối đa 10 điều kiện lọc");
        for (Object row : rows) {
            if (!(row instanceof Map<?, ?> filter) || filter.keySet().stream().anyMatch(key -> !FILTER_KEYS.contains(key))) {
                throw error("Bộ lọc không hợp lệ");
            }
            String op = text(filter, "op", "");
            Object value = filter.get("value");
            // Model gửi mảng cho in/between dưới dạng chuỗi JSON.
            if (LIST_OPERATORS.contains(op) && value instanceof String json) {
                try {
                    value = mapper.readValue(json, List.class);
                } catch (RuntimeException e) {
                    throw error("in/between cần mảng JSON trong value");
                }
            }
            filters.add(new Filter(text(filter, "field", ""), op, value));
        }
        return filters;
    }

    /** Giới hạn số dòng trong khoảng cho phép; không có thì dùng mặc định. */
    private static int parseLimit(Object value) {
        if (value == null) return StructuredQuerySpec.DEFAULT_LIMIT;
        try {
            return new BigDecimal(value.toString()).intValueExact();
        } catch (RuntimeException e) {
            throw error("limit phải là số nguyên");
        }
    }

    /** Giá trị chuỗi theo khóa, không có thì dùng mặc định. */
    private static String text(Map<?, ?> map, String key, String fallback) {
        Object value = map.get(key);
        return value == null ? fallback : value.toString().trim();
    }

    /** Giá trị chuỗi theo khóa; rỗng thì null. */
    private static String nullable(Map<?, ?> map, String key) {
        String value = text(map, key, "");
        return value.isBlank() ? null : value;
    }

    /** Lỗi truy vấn trả cho model. */
    private static ChatAiToolException error(String message) {
        return new ChatAiToolException(message);
    }
}
