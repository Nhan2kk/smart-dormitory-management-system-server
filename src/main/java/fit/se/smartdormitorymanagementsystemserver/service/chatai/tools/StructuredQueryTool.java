package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Column;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCaller;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolScope;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.ChatAiQueryableRegistry;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQueryExecutor;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQuerySpec;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQueryValidator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Tra cứu có cấu trúc cho câu hỏi không có công cụ nghiệp vụ riêng. Model chỉ chọn thực thể/trường trong
 * danh mục đóng của {@link ChatAiQueryableRegistry}; không có SQL hay đường dẫn JPA do model tạo ra.
 */
@Component
public class StructuredQueryTool implements ChatAiTool {
    private final ChatAiQueryableRegistry registry;
    private final StructuredQueryValidator validator;
    private final StructuredQueryExecutor executor;
    private final DatabaseQueryReader reader;
    private final ChatAiDataShaper shaper;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public StructuredQueryTool(
            ChatAiQueryableRegistry registry,
            StructuredQueryValidator validator,
            StructuredQueryExecutor executor,
            DatabaseQueryReader reader,
            ChatAiDataShaper shaper) {
        this.registry = registry;
        this.validator = validator;
        this.executor = executor;
        this.reader = reader;
        this.shaper = shaper;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "tra_cuu_du_lieu";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Tra cứu chỉ đọc theo thực thể/trường cho phép. Ưu tiên công cụ nghiệp vụ; dùng count/sum cho câu "
                + "hỏi đếm/tổng, không đếm danh sách bị giới hạn. Bộ lọc tối đa 10, số dòng tối đa 50. Không có "
                + "SQL hay dữ liệu nhạy cảm.";
    }

    /** Nối danh mục thực thể/trường mà chính người hỏi được dùng để model biết cấu trúc hợp lệ. */
    @Override
    public String descriptionFor(ChatAiCaller caller, ChatAiConfiguration configuration) {
        String catalog = registry.available(caller, configuration).stream()
                .map(StructuredQueryTool::describe)
                .collect(Collectors.joining("; "));
        return description() + " Danh mục của người hỏi: " + catalog;
    }

    /** Nhóm công cụ: quản lý, sinh viên hay dữ liệu chung. */
    @Override
    public ChatAiToolScope scope() {
        return ChatAiToolScope.MANAGEMENT;
    }

    /** Nguồn dữ liệu (bật/tắt ở trang cấu hình chat AI) của công cụ. */
    @Override
    public String dataSourceId() {
        return ChatAiDataSources.STRUCTURED_QUERY;
    }

    /** Vai trò được dùng công cụ. */
    @Override
    public Set<UserRole> allowedRoles() {
        return Set.of(UserRole.ADMIN, UserRole.EMPLOYEE, UserRole.STUDENT);
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of();
    }

    /** Tham số model được truyền khi gọi công cụ. */
    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(ChatAiToolParameter.query());
    }

    /** Thực thi công cụ: tra cứu chỉ đọc theo thực thể/trường cho phép. */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        ChatAiCaller caller = reader.caller();
        StructuredQuerySpec spec = validator.parse(arguments.query());
        ChatAiQueryableRegistry.Entity entity = validator.validate(spec, caller);
        StructuredQueryExecutor.Result result = executor.execute(spec, caller);
        return ChatAiToolOutput.of(shaper.tree(result), block(spec, entity, result));
    }

    /** Khối dữ liệu bảng từ kết quả truy vấn có cấu trúc. */
    private ChatAiDataBlock block(
            StructuredQuerySpec spec, ChatAiQueryableRegistry.Entity entity, StructuredQueryExecutor.Result result) {
        String title = "chatDatabase.titles." + entity.name();
        if ("list".equals(result.aggregation())) {
            List<Column> columns = entity.fields().stream()
                    .filter(field -> !field.sensitive())
                    .map(field -> new Column(field.name(), DatabaseQueryReader.columnFormat(field.type())))
                    .toList();
            return shaper.table(title, reader.scope(), columns, shaper.tree(result.rows()), result.total());
        }
        String valueFormat = spec.field() == null
                ? "number"
                : DatabaseQueryReader.columnFormat(entity.field(spec.field()).type());
        if (spec.groupBy() != null) {
            List<Column> columns = List.of(new Column("group", "text"), new Column("value", valueFormat));
            return shaper.table(
                    title, reader.scope(), columns, shaper.tree(result.groups()), result.groups().size());
        }
        return ChatAiDataBlock.stats(
                title, reader.scope(), List.of(new ChatAiDataBlock.Stat("value", result.value(), valueFormat)));
    }

    /** Mô tả thực thể và các trường được phép lọc gửi model. */
    private static String describe(ChatAiQueryableRegistry.Entity entity) {
        String fields = entity.fields().stream()
                .filter(field -> !field.sensitive())
                .map(field -> field.name() + ":" + field.type().name().toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(","));
        return entity.name() + " (" + entity.description() + "): " + fields;
    }
}
