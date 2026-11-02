package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Column;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiFacts;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.StudentDebtService;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Công cụ chat AI: danh sách hóa đơn/khoản phí của chính sinh viên đang hỏi (tối đa 20 khoản mới nhất), lọc theo nhóm: outstanding (chưa trả), overdue (quá hạn), dueSoon (sắp đến hạn), paid (đã trả), all (tất cả).
 */
@Component
public class StudentBillsTool extends StudentChatAiTool {
    private static final int LIMIT = 20;
    private static final List<String> FIELDS = List.of(
            "code", "title", "chargeType", "amount", "status", "dueDate", "paidAt", "daysLeft");
    private static final List<Column> COLUMNS = List.of(
            new Column("title", "text"), new Column("amount", "money"), new Column("status", "status"),
            new Column("dueDate", "date"), new Column("paidAt", "date"));

    private final StudentDebtService studentDebtService;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public StudentBillsTool(ChatAiDataShaper shaper, StudentDebtService studentDebtService) {
        super(shaper);
        this.studentDebtService = studentDebtService;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "xem_hoa_don";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Danh sách hóa đơn/khoản phí của chính sinh viên đang hỏi (tối đa 20 khoản mới nhất), "
                + "lọc theo nhóm: outstanding (chưa trả), overdue (quá hạn), dueSoon (sắp đến hạn), "
                + "paid (đã trả), all (tất cả).";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.BILL_READ);
    }

    /** Tham số model được truyền khi gọi công cụ. */
    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(ChatAiToolParameter.oneOf(
                "nhom", "Nhóm hóa đơn cần xem, mặc định all.",
                List.of("outstanding", "overdue", "dueSoon", "paid", "all")));
    }

    /** Khóa câu hỏi gợi ý hiển thị ở màn chat khi người dùng có công cụ này. */
    @Override
    public List<String> suggestionKeys() {
        return List.of("chatAssistant.dataQuestions.myBills");
    }

    /**
     * Thực thi công cụ: danh sách hóa đơn/khoản phí của chính sinh viên đang hỏi (tối đa 20 khoản mới nhất), lọc theo nhóm: outstanding (chưa trả), overdue (quá hạn), dueSoon (sắp đến hạn), paid (đã trả), all (tất cả).
     */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        String group = arguments.text("nhom") == null ? "all" : arguments.text("nhom");
        PageResponse<StudentDebtResponse> page =
                studentDebtService.search(new StudentDebtSearchRequest(0, LIMIT, group, null));
        ArrayNode items = shaper.pickAll(page.content(), FIELDS);
        ObjectNode data = shaper.object();
        data.put("group", group);
        data.put("total", page.totalElements());
        data.set("items", items);
        StudentDebtSummaryResponse summary = studentDebtService.summary();
        data.set("facts", new ChatAiFacts(shaper, arguments.language())
                .add(ChatAiFacts.OUTSTANDING, summary.outstandingAmount(),
                        "Tổng số tiền bạn còn phải trả: %s.", "Total amount you still owe: %s.")
                .add(ChatAiFacts.MONEY, summary.overdueAmount(),
                        "Trong đó đã quá hạn: %s.", "Of which overdue: %s.")
                .toJson());
        return ChatAiToolOutput.of(
                data,
                shaper.table("chatAssistant.data.titles.bills", SCOPE, COLUMNS, items, page.totalElements()));
    }
}
