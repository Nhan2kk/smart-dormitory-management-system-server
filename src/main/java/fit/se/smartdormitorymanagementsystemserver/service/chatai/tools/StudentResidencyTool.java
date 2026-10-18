package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Stat;
import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.ResidencyRecordService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.node.ObjectNode;

@Component
public class StudentResidencyTool extends StudentChatAiTool {
    private static final List<String> FIELDS = List.of(
            "code", "recordType", "buildingName", "floorName", "roomCode", "bedCode",
            "effectiveDate", "expectedEndDate", "pricingPeriod");

    private final CurrentUserService currentUserService;
    private final ResidencyRecordService residencyRecordService;

    public StudentResidencyTool(
            ChatAiDataShaper shaper,
            CurrentUserService currentUserService,
            ResidencyRecordService residencyRecordService) {
        super(shaper);
        this.currentUserService = currentUserService;
        this.residencyRecordService = residencyRecordService;
    }

    @Override
    public String name() {
        return "xem_luu_tru_hien_tai";
    }

    @Override
    public String description() {
        return "Hồ sơ lưu trú hiện tại của chính sinh viên đang hỏi: tòa, tầng, phòng, giường, "
                + "ngày bắt đầu ở, ngày dự kiến kết thúc và kỳ tính tiền.";
    }

    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.RESIDENCY_READ);
    }

    @Override
    public List<String> suggestionKeys() {
        return List.of("chatAssistant.dataQuestions.myResidency");
    }

    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        String studentId = currentUserService.getCurrentStudent().getId();
        ResidencyRecordResponse record;
        try {
            record = residencyRecordService.getCurrentOrThrow(studentId);
        } catch (ApiException exception) {
            if (exception.getStatus() != HttpStatus.NOT_FOUND) throw exception;
            ObjectNode empty = shaper.object();
            empty.putNull("current");
            empty.put("note", "Sinh viên chưa có hồ sơ lưu trú hiện tại.");
            return ChatAiToolOutput.of(empty);
        }
        ObjectNode data = shaper.object();
        data.set("current", shaper.pick(record, FIELDS));
        return ChatAiToolOutput.of(
                data,
                ChatAiDataBlock.stats("chatAssistant.data.titles.residency", SCOPE, List.of(
                        new Stat("buildingName", record.buildingName(), "text"),
                        new Stat("roomCode", record.roomCode(), "text"),
                        new Stat("bedCode", record.bedCode(), "text"),
                        new Stat("effectiveDate", record.effectiveDate(), "date"),
                        new Stat("expectedEndDate", record.expectedEndDate(), "date"),
                        new Stat("pricingPeriod", record.pricingPeriod(), "status"))));
    }
}
