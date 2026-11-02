package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Column;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCaller;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCallerResolver;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolScope;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.ChatAiQueryableRegistry.FieldType;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.ChatAiQueryableRegistry;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQueryExecutor;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQuerySpec.Filter;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQuerySpec;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Cửa đọc dùng chung cho các công cụ tra cứu database: mọi truy vấn đi qua {@link StructuredQueryExecutor}
 * nên luôn áp đúng quyền, phạm vi sinh viên và danh sách trường được phép của người đang hỏi.
 */
@Component
public class DatabaseQueryReader {
    private static final int MAX_GROUPS = 50;
    private static final Set<String> MONEY_KEYS = Set.of(
            "amount", "price", "monthlyPrice", "newPrice", "totalAmount", "unitPrice",
            "roomRevenue", "utilityRevenue", "otherRevenue");
    private static final Set<String> NUMBER_KEYS = Set.of(
            "capacity", "count", "totalBeds", "occupiedBeds", "quota", "registered", "paid",
            "lowerInclusive", "upperExclusive");

    private final ChatAiDataShaper shaper;
    private final ChatAiCallerResolver callers;
    private final StructuredQueryExecutor executor;
    private final ChatAiQueryableRegistry registry;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public DatabaseQueryReader(
            ChatAiDataShaper shaper,
            ChatAiCallerResolver callers,
            StructuredQueryExecutor executor,
            ChatAiQueryableRegistry registry) {
        this.shaper = shaper;
        this.callers = callers;
        this.executor = executor;
        this.registry = registry;
    }

    /** Người đang hỏi (vai trò, quyền, sinh viên liên kết). */
    public ChatAiCaller caller() {
        return callers.current();
    }

    /** Phạm vi hiển thị của bảng dữ liệu theo vai trò người hỏi. */
    public String scope() {
        ChatAiToolScope scope = caller().role() == UserRole.STUDENT
                ? ChatAiToolScope.PERSONAL
                : ChatAiToolScope.MANAGEMENT;
        return scope.wireValue();
    }

    /** Định nghĩa thực thể được phép truy vấn theo tên. */
    public ChatAiQueryableRegistry.Entity entity(String name) {
        return registry.require(name, caller());
    }

    /** Liệt kê bản ghi của thực thể theo bộ lọc (trong phạm vi quyền của người hỏi). */
    public StructuredQueryExecutor.Result list(String entity, List<Filter> filters) {
        return executor.execute(StructuredQuerySpec.list(entity, filters), caller());
    }

    /** Đếm bản ghi theo bộ lọc, có thể nhóm theo một trường. */
    public StructuredQueryExecutor.Result count(String entity, List<Filter> filters, String groupBy) {
        return executor.execute(
                new StructuredQuerySpec(entity, filters, "count", null, groupBy, null, "asc", MAX_GROUPS), caller());
    }

    /** Tính tổng một trường số theo bộ lọc. */
    public StructuredQueryExecutor.Result sum(String entity, List<Filter> filters, String field) {
        return executor.execute(
                new StructuredQuerySpec(entity, filters, "sum", field, null, null, "asc", MAX_GROUPS), caller());
    }

    /** Bảng hiển thị theo đúng các trường được phép của thực thể (bỏ cột id). */
    public ChatAiDataBlock entityTable(String entity, StructuredQueryExecutor.Result result) {
        List<Column> columns = entity(entity).fields().stream()
                .filter(field -> !field.sensitive() && !field.name().equals("id"))
                .map(field -> new Column(field.name(), columnFormat(field.type())))
                .toList();
        return shaper.table(
                "chatDatabase.titles." + entity, scope(), columns, shaper.tree(result.rows()), result.total());
    }

    /** Bảng hiển thị dựng từ các dòng tự tổng hợp; kiểu cột suy ra từ tên khóa. */
    public ChatAiDataBlock table(String title, List<Map<String, Object>> rows, long total) {
        List<Column> columns = rows.isEmpty()
                ? List.of()
                : rows.getFirst().keySet().stream().map(key -> new Column(key, keyFormat(key))).toList();
        return shaper.table("chatDatabase.titles." + title, scope(), columns, shaper.tree(rows), total);
    }

    /** Định dạng hiển thị cột theo kiểu trường (tiền, ngày, số...). */
    public static String columnFormat(FieldType type) {
        return switch (type) {
            case MONEY -> "money";
            case NUMBER -> "number";
            case DATE -> "date";
            case ENUM -> "status";
            default -> "text";
        };
    }

    /** Định dạng hiển thị suy ra từ tên khóa. */
    private static String keyFormat(String key) {
        if (MONEY_KEYS.contains(key)) return "money";
        if (NUMBER_KEYS.contains(key)) return "number";
        if (key.endsWith("At") || key.endsWith("From") || key.endsWith("End")) return "date";
        return "text";
    }
}
