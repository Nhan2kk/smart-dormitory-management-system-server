package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Stat;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiFacts;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.StudentDebtService;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.node.ObjectNode;

@Component
public class StudentDebtSummaryTool extends StudentChatAiTool {
    private final StudentDebtService studentDebtService;

    public StudentDebtSummaryTool(ChatAiDataShaper shaper, StudentDebtService studentDebtService) {
        super(shaper);
        this.studentDebtService = studentDebtService;
    }

    @Override
    public String name() {
        return "xem_cong_no";
    }

    @Override
    public String description() {
        return "Tổng hợp công nợ của chính sinh viên đang hỏi (VND): còn phải trả, quá hạn, "
                + "sắp đến hạn, đã trả và đã trả trong năm nay, kèm số khoản.";
    }

    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.BILL_READ);
    }

    @Override
    public List<String> suggestionKeys() {
        return List.of("chatAssistant.dataQuestions.myDebt");
    }

    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        StudentDebtSummaryResponse summary = studentDebtService.summary();
        ChatAiFacts facts = new ChatAiFacts(shaper, arguments.language())
                .add(ChatAiFacts.OUTSTANDING, summary.outstandingAmount(),
                        "Tổng số tiền bạn còn phải trả: %s.", "Total amount you still owe: %s.")
                .add(ChatAiFacts.MONEY, summary.overdueAmount(),
                        "Trong đó đã quá hạn: %s.", "Of which overdue: %s.")
                .add(ChatAiFacts.MONEY, summary.dueSoonAmount(),
                        "Sắp đến hạn: %s.", "Due soon: %s.")
                .add(ChatAiFacts.MONEY, summary.paidThisYearAmount(),
                        "Đã trả trong năm nay: %s.", "Paid this year: %s.");
        ObjectNode data = (ObjectNode) shaper.tree(summary);
        data.set("facts", facts.toJson());
        return ChatAiToolOutput.of(
                data,
                ChatAiDataBlock.stats("chatAssistant.data.titles.debt", SCOPE, List.of(
                        new Stat("outstandingAmount", summary.outstandingAmount(), "money"),
                        new Stat("overdueAmount", summary.overdueAmount(), "money"),
                        new Stat("dueSoonAmount", summary.dueSoonAmount(), "money"),
                        new Stat("paidThisYearAmount", summary.paidThisYearAmount(), "money"),
                        new Stat("outstandingCount", summary.outstandingCount(), "number"),
                        new Stat("overdueCount", summary.overdueCount(), "number"))));
    }
}
