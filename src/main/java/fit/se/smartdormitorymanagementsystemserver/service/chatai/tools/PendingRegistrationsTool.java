package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Column;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationResponse;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@Component
public class PendingRegistrationsTool extends ManagementChatAiTool {
    private static final int LIMIT = 10;
    private static final List<String> FIELDS = List.of(
            "campaignCode", "buildingName", "roomCode", "bedCode", "pricingPeriod", "totalAmount", "status",
            "paidAt", "createdAt");
    private static final List<Column> COLUMNS = List.of(
            new Column("campaignCode", "text"), new Column("buildingName", "text"), new Column("roomCode", "text"),
            new Column("bedCode", "text"), new Column("totalAmount", "money"), new Column("paidAt", "datetime"));

    private final RegistrationService registrationService;

    public PendingRegistrationsTool(ChatAiDataShaper shaper, RegistrationService registrationService) {
        super(shaper);
        this.registrationService = registrationService;
    }

    @Override
    public String name() {
        return "dang_ky_dang_cho";
    }

    @Override
    public String description() {
        return "Đơn đăng ký KTX trong các đợt đang mở: số đơn đã thanh toán chờ duyệt (PAID), số đơn chờ "
                + "thanh toán (PENDING_PAYMENT), số đơn đã duyệt và tối đa 10 đơn chờ duyệt mới nhất.";
    }

    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.REGISTRATION_READ);
    }

    @Override
    public List<String> suggestionKeys() {
        return List.of("chatAssistant.dataQuestions.pendingRegistrations");
    }

    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        PageResponse<RegistrationResponse> awaitingApproval = registrationService.search(0, LIMIT, "PAID");
        long awaitingPayment = registrationService.search(0, 1, "PENDING_PAYMENT").totalElements();
        long approved = registrationService.search(0, 1, "APPROVED").totalElements();
        ArrayNode items = shaper.pickAll(awaitingApproval.content(), FIELDS);

        ObjectNode data = shaper.object();
        data.put("awaitingApproval", awaitingApproval.totalElements());
        data.put("awaitingPayment", awaitingPayment);
        data.put("approved", approved);
        data.set("awaitingApprovalItems", items);
        return ChatAiToolOutput.of(
                data,
                shaper.table("chatAssistant.data.titles.pendingRegistrations", SCOPE, COLUMNS,
                        items, awaitingApproval.totalElements()));
    }
}
