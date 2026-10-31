package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.ChatAiQueryableRegistry;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQueryExecutor;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQuerySpec.Filter;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.node.ObjectNode;

/**
 * Công cụ tra cứu một thực thể cố định trong danh mục structured query. Lớp con chỉ khai báo thực thể,
 * mô tả, quyền và cách ánh xạ tham số sang bộ lọc; phần đọc, đếm theo trạng thái và tính tổng tiền
 * dùng chung ở đây.
 */
abstract class EntityLookupTool extends ManagementChatAiTool {
    private static final List<String> AMOUNT_FIELDS = List.of("amount", "cost");

    /** Một tham số công cụ và bộ lọc tương ứng trên trường của thực thể. */
    protected record Binding(ChatAiToolParameter parameter, String field, String operator) {
        static Binding contains(String name, String field, String description) {
            return new Binding(ChatAiToolParameter.text(name, description, 100, false), field, "contains");
        }

        static Binding status(String name, String field, String description) {
            String hint = description + " Dùng mã trạng thái trong database (viết HOA).";
            return new Binding(ChatAiToolParameter.text(name, hint, 40, false), field, "eq");
        }

        static Binding date(String name, String field, String operator) {
            return new Binding(
                    ChatAiToolParameter.date(name, "Ngày theo giờ Việt Nam, YYYY-MM-DD."), field, operator);
        }

        static Binding month(String name, String field, String description) {
            return new Binding(ChatAiToolParameter.month(name, description), field, "between");
        }
    }

    protected final DatabaseQueryReader reader;

    protected EntityLookupTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper);
        this.reader = reader;
    }

    /** Tên thực thể trong {@link ChatAiQueryableRegistry}. */
    protected abstract String entity();

    /** Mô tả nghiệp vụ; phần cam kết về tổng/giới hạn được nối thêm ở {@link #description()}. */
    protected abstract String summary();

    protected abstract List<Binding> bindings();

    @Override
    public String description() {
        return summary() + " Tổng và các phép gộp tính trên toàn bộ dữ liệu khớp lọc; danh sách hiển thị "
                + "tối đa 20 dòng. Dữ liệu chỉ đọc.";
    }

    @Override
    public List<ChatAiToolParameter> parameters() {
        return bindings().stream().map(Binding::parameter).toList();
    }

    @Override
    public List<String> suggestionKeys() {
        return List.of("chatDatabase.questions." + name());
    }

    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        List<Filter> filters = filters(arguments);
        ChatAiQueryableRegistry.Entity definition = reader.entity(entity());
        StructuredQueryExecutor.Result result = reader.list(entity(), filters);

        ObjectNode data = shaper.object();
        data.put("total", result.total());
        data.put("rowsListed", result.rows().size());
        data.put("truncated", result.truncated());
        data.set("items", shaper.tree(result.rows()));
        if (hasField(definition, "status")) {
            data.set("groups", shaper.tree(reader.count(entity(), filters, "status").groups()));
        }
        for (String amount : AMOUNT_FIELDS) {
            if (hasField(definition, amount)) {
                data.set("totalAmount", shaper.tree(reader.sum(entity(), filters, amount).value()));
            }
        }
        return ChatAiToolOutput.of(data, reader.entityTable(entity(), result));
    }

    private List<Filter> filters(ChatAiToolArguments arguments) {
        List<Filter> filters = new ArrayList<>();
        for (Binding binding : bindings()) {
            Object value = value(binding.parameter(), arguments);
            if (value != null) filters.add(new Filter(binding.field(), binding.operator(), value));
        }
        return filters;
    }

    private static Object value(ChatAiToolParameter parameter, ChatAiToolArguments arguments) {
        return switch (parameter.type()) {
            case MONTH -> {
                YearMonth month = arguments.month(parameter.name());
                yield month == null
                        ? null
                        : List.of(month.atDay(1).toString(), month.atEndOfMonth().toString());
            }
            case DATE -> arguments.date(parameter.name()) == null
                    ? null
                    : arguments.date(parameter.name()).toString();
            default -> arguments.text(parameter.name());
        };
    }

    private static boolean hasField(ChatAiQueryableRegistry.Entity definition, String name) {
        return definition.fields().stream().anyMatch(field -> field.name().equals(name));
    }
}
