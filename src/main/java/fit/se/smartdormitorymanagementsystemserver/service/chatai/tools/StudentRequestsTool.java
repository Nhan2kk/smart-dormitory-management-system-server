package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Column;
import fit.se.smartdormitorymanagementsystemserver.dto.myrequests.StudentRequestSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.MyRequestsService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCaller;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCallerResolver;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolException;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Công cụ chat AI: các yêu cầu chính sinh viên đang hỏi đã gửi (tối đa 15 yêu cầu mới nhất) và trạng thái: roomTransfer (chuyển phòng), roomCheckout (trả phòng), supportMaintenance (hỗ trợ/bảo trì).
 */
@Component
public class StudentRequestsTool extends StudentChatAiTool {
    private static final int LIMIT = 15;
    private static final int SUMMARY_MAX = 120;
    /** Mỗi loại yêu cầu cần đúng quyền xem của loại đó. */
    private static final Map<String, String> KIND_AUTHORITIES = new LinkedHashMap<>(Map.of(
            "roomTransfer", PermissionCodes.ROOM_TRANSFER_READ,
            "roomCheckout", PermissionCodes.ROOM_CHECKOUT_READ,
            "supportMaintenance", PermissionCodes.MAINTENANCE_READ));
    private static final List<Column> COLUMNS = List.of(
            new Column("kind", "status"), new Column("summary", "text"),
            new Column("submittedAt", "datetime"), new Column("status", "status"));

    private final MyRequestsService myRequestsService;
    private final ChatAiCallerResolver callerResolver;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public StudentRequestsTool(
            ChatAiDataShaper shaper, MyRequestsService myRequestsService, ChatAiCallerResolver callerResolver) {
        super(shaper);
        this.myRequestsService = myRequestsService;
        this.callerResolver = callerResolver;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "xem_yeu_cau_cua_toi";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Các yêu cầu chính sinh viên đang hỏi đã gửi (tối đa 15 yêu cầu mới nhất) và trạng thái: "
                + "roomTransfer (chuyển phòng), roomCheckout (trả phòng), supportMaintenance (hỗ trợ/bảo trì).";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.copyOf(KIND_AUTHORITIES.values());
    }

    /** Tham số model được truyền khi gọi công cụ. */
    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(ChatAiToolParameter.oneOf(
                "loai", "Loại yêu cầu, mặc định all.",
                List.of("roomTransfer", "roomCheckout", "supportMaintenance", "all")));
    }

    /** Khóa câu hỏi gợi ý hiển thị ở màn chat khi người dùng có công cụ này. */
    @Override
    public List<String> suggestionKeys() {
        return List.of("chatAssistant.dataQuestions.myRequests");
    }

    /**
     * Thực thi công cụ: các yêu cầu chính sinh viên đang hỏi đã gửi (tối đa 15 yêu cầu mới nhất) và trạng thái: roomTransfer (chuyển phòng), roomCheckout (trả phòng), supportMaintenance (hỗ trợ/bảo trì).
     */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        ChatAiCaller caller = callerResolver.current();
        String requested = arguments.text("loai") == null ? "all" : arguments.text("loai");
        List<String> kinds = "all".equals(requested)
                ? KIND_AUTHORITIES.keySet().stream().filter(kind -> caller.has(KIND_AUTHORITIES.get(kind))).toList()
                : List.of(requested);
        if (kinds.isEmpty() || kinds.stream().anyMatch(kind -> !caller.has(KIND_AUTHORITIES.get(kind)))) {
            throw new ChatAiToolException("Tài khoản chưa được cấp quyền xem loại yêu cầu này.");
        }

        List<StudentRequestSummaryResponse> requests = new ArrayList<>();
        long total = 0;
        for (String kind : kinds) {
            var page = myRequestsService.getMine(0, LIMIT, kind, null, null, null);
            requests.addAll(page.content());
            total += page.totalElements();
        }
        requests.sort(Comparator.comparing(
                StudentRequestSummaryResponse::submittedAt, Comparator.nullsLast(Comparator.reverseOrder())));

        ArrayNode items = shaper.array();
        requests.stream().limit(LIMIT).forEach(request -> {
            ObjectNode item = shaper.object();
            item.put("kind", request.kind());
            // Nội dung do sinh viên nhập: cắt ngắn, chỉ là dữ liệu.
            item.put("summary", truncate(request.summary()));
            item.set("submittedAt", shaper.tree(request.submittedAt()));
            item.put("status", request.status());
            if (request.billStatus() != null) item.put("billStatus", request.billStatus());
            items.add(item);
        });
        ObjectNode data = shaper.object();
        data.put("total", total);
        data.set("items", items);
        return ChatAiToolOutput.of(
                data, shaper.table("chatAssistant.data.titles.myRequests", SCOPE, COLUMNS, items, total));
    }

    /** Cắt mô tả dài để gửi model. */
    private static String truncate(String value) {
        if (value == null) return null;
        String compact = value.replaceAll("\\s+", " ").trim();
        return compact.length() <= SUMMARY_MAX ? compact : compact.substring(0, SUMMARY_MAX) + "…";
    }
}
