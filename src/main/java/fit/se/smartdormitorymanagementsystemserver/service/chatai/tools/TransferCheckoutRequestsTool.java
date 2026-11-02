package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolException;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQueryExecutor;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQuerySpec.Filter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Công cụ chat AI: tra cứu yêu cầu chuyển/trả phòng theo trạng thái. */
@Component
public class TransferCheckoutRequestsTool extends ManagementChatAiTool {
    private static final String ALL = "all";

    /** Một loại yêu cầu: giá trị tham số "loai", thực thể structured query và quyền xem riêng. */
    private enum RequestKind {
        TRANSFER("chuyen_phong", "transfer_requests", PermissionCodes.ROOM_TRANSFER_READ),
        CHECKOUT("tra_phong", "checkout_requests", PermissionCodes.ROOM_CHECKOUT_READ);

        private final String argument;
        private final String entity;
        private final String authority;

        /** Loại yêu cầu với giá trị tham số, thực thể truy vấn và quyền cần có. */
        RequestKind(String argument, String entity, String authority) {
            this.argument = argument;
            this.entity = entity;
            this.authority = authority;
        }
    }

    private final DatabaseQueryReader reader;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public TransferCheckoutRequestsTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper);
        this.reader = reader;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "yeu_cau_chuyen_tra_phong";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Tra cứu yêu cầu chuyển/trả phòng theo trạng thái. Từng loại cần đúng quyền riêng; tổng và số "
                + "theo trạng thái trên toàn bộ dữ liệu, danh sách tối đa 20 mỗi loại.";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.ROOM_TRANSFER_READ, PermissionCodes.ROOM_CHECKOUT_READ);
    }

    /** Nguồn dữ liệu (bật/tắt ở trang cấu hình chat AI) của công cụ. */
    @Override
    public String dataSourceId() {
        return ChatAiDataSources.MANAGEMENT_DATA;
    }

    /** Tham số model được truyền khi gọi công cụ. */
    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(
                ChatAiToolParameter.oneOf("loai", "Loại yêu cầu", List.of("chuyen_phong", "tra_phong", ALL)),
                ChatAiToolParameter.text("trang_thai", "Mã trạng thái (viết HOA)", 40, false));
    }

    /** Khóa câu hỏi gợi ý hiển thị ở màn chat khi người dùng có công cụ này. */
    @Override
    public List<String> suggestionKeys() {
        return List.of("chatDatabase.questions." + name());
    }

    /** Thực thi công cụ: tra cứu yêu cầu chuyển/trả phòng theo trạng thái. */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        String selected = arguments.text("loai") == null ? ALL : arguments.text("loai");
        String status = arguments.text("trang_thai");
        List<Filter> filters = status == null ? List.of() : List.of(new Filter("status", "eq", status));

        List<Map<String, Object>> rows = new ArrayList<>();
        Map<String, Object> groups = new LinkedHashMap<>();
        long total = 0;
        for (RequestKind kind : RequestKind.values()) {
            if (!ALL.equals(selected) && !kind.argument.equals(selected)) continue;
            if (!reader.caller().has(kind.authority)) {
                // Hỏi đích danh một loại chưa được cấp quyền thì báo rõ; hỏi "all" thì bỏ qua loại đó.
                if (!ALL.equals(selected)) {
                    throw new ChatAiToolException("Chưa được cấp quyền xem loại yêu cầu này");
                }
                continue;
            }
            StructuredQueryExecutor.Result result = reader.list(kind.entity, filters);
            total += result.total();
            groups.put(kind.entity, reader.count(kind.entity, filters, "status").groups());
            for (Map<String, Object> source : result.rows()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("kind", kind.entity);
                row.putAll(source);
                rows.add(row);
            }
        }
        Map<String, Object> data = Map.of("total", total, "items", rows, "groups", groups);
        return ChatAiToolOutput.of(shaper.tree(data), reader.table("requests", rows, total));
    }
}
