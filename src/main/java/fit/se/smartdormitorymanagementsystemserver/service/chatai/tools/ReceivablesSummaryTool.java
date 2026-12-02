package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Column;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Stat;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.PaymentLedgerSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.ReceivableResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.ReceivableSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiFacts;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.PaymentLedgerService;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Công cụ chat AI: công nợ toàn KTX (VND): tổng số khoản phải thu, đã thu, chưa thu, quá hạn, tổng tiền đã thu và còn phải thu, kèm tối đa 10 khoản quá hạn.
 */
@Component
public class ReceivablesSummaryTool extends ManagementChatAiTool {
    private static final int LIMIT = 10;
    private static final List<String> OVERDUE_FIELDS = List.of(
            "studentCode", "studentName", "building", "room", "chargeType", "amount", "collected", "dueDate");
    private static final List<Column> COLUMNS = List.of(
            new Column("studentName", "text"), new Column("studentCode", "text"), new Column("room", "text"),
            new Column("chargeType", "status"), new Column("amount", "money"), new Column("dueDate", "date"));

    private final PaymentLedgerService paymentLedgerService;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public ReceivablesSummaryTool(ChatAiDataShaper shaper, PaymentLedgerService paymentLedgerService) {
        super(shaper);
        this.paymentLedgerService = paymentLedgerService;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "cong_no_tong_hop";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Công nợ toàn KTX (VND): tổng số khoản phải thu, đã thu, chưa thu, quá hạn, tổng tiền đã thu "
                + "và còn phải thu, kèm tối đa 10 khoản quá hạn. Có thể lọc theo ngày tạo khoản phải thu.";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.BILL_READ);
    }

    /** Tham số model được truyền khi gọi công cụ. */
    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(
                ChatAiToolParameter.date("tu_ngay", "Lọc khoản phải thu tạo từ ngày (YYYY-MM-DD)."),
                ChatAiToolParameter.date("den_ngay", "Lọc khoản phải thu tạo đến ngày (YYYY-MM-DD)."));
    }

    /** Khóa câu hỏi gợi ý hiển thị ở màn chat khi người dùng có công cụ này. */
    @Override
    public List<String> suggestionKeys() {
        return List.of("chatAssistant.dataQuestions.receivables");
    }

    /**
     * Thực thi công cụ: công nợ toàn KTX (VND): tổng số khoản phải thu, đã thu, chưa thu, quá hạn, tổng tiền đã thu và còn phải thu, kèm tối đa 10 khoản quá hạn.
     */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        String from = text(arguments.date("tu_ngay"));
        String to = text(arguments.date("den_ngay"));
        ReceivableSummaryResponse summary = paymentLedgerService.summarizeReceivables(
                new PaymentLedgerSearchRequest(null, null, null, null, null, null, null, from, to, null, null));
        PageResponse<ReceivableResponse> overdue = paymentLedgerService.searchReceivables(
                new PaymentLedgerSearchRequest(0, LIMIT, null, "overdue", null, null, null, from, to, null, null));
        ArrayNode overdueItems = shaper.pickAll(overdue.content(), OVERDUE_FIELDS);

        ObjectNode data = shaper.object();
        if (from != null) data.put("from", from);
        if (to != null) data.put("to", to);
        data.set("summary", shaper.tree(summary));
        data.set("overdueItems", overdueItems);
        data.set("facts", new ChatAiFacts(shaper, arguments.language())
                .add(ChatAiFacts.OUTSTANDING, summary.outstandingAmount(),
                        "Tổng số tiền KTX còn phải thu: %s.", "Total receivables still outstanding: %s.")
                .add(ChatAiFacts.MONEY, summary.collectedAmount(),
                        "Tổng số tiền đã thu: %s.", "Total collected: %s.")
                .toJson());
        return ChatAiToolOutput.of(
                data,
                ChatAiDataBlock.stats("chatAssistant.data.titles.receivables", SCOPE, List.of(
                        new Stat("collectedAmount", summary.collectedAmount(), "money"),
                        new Stat("outstandingAmount", summary.outstandingAmount(), "money"),
                        new Stat("totalReceivables", summary.total(), "number"),
                        new Stat("paidCount", summary.paid(), "number"),
                        new Stat("unpaidCount", summary.unpaid(), "number"),
                        new Stat("overdueCount", summary.overdue(), "number"))),
                shaper.table("chatAssistant.data.titles.overdueReceivables", SCOPE, COLUMNS,
                        overdueItems, overdue.totalElements()));
    }

    /** Ngày dạng chuỗi; null thì rỗng. */
    private static String text(LocalDate date) {
        return date == null ? null : date.toString();
    }
}
