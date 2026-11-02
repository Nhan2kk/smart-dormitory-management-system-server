package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Column;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotIncidentResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentStatus;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.IotIncidentService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Công cụ chat AI: sự cố điện nước do IoT/AI phát hiện chưa xử lý xong (OPEN: mới, ACKNOWLEDGED: đã tiếp nhận): số lượng theo trạng thái và tối đa 20 sự cố mới nhất (phòng, loại, mức độ, thời điểm).
 */
@Component
public class IotIncidentsTool extends ManagementChatAiTool {
    private static final int LIMIT = 20;
    private static final List<Column> COLUMNS = List.of(
            new Column("roomCode", "text"), new Column("type", "status"), new Column("severity", "status"),
            new Column("status", "status"), new Column("lastDetectedAt", "datetime"));

    private final IotIncidentService incidentService;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public IotIncidentsTool(ChatAiDataShaper shaper, IotIncidentService incidentService) {
        super(shaper);
        this.incidentService = incidentService;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "su_co_iot_dang_mo";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Sự cố điện nước do IoT/AI phát hiện chưa xử lý xong (OPEN: mới, ACKNOWLEDGED: đã tiếp nhận): "
                + "số lượng theo trạng thái và tối đa 20 sự cố mới nhất (phòng, loại, mức độ, thời điểm).";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.IOT_READ, PermissionCodes.AI_READ);
    }

    /** Tham số model được truyền khi gọi công cụ. */
    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(ChatAiToolParameter.oneOf(
                "muc_do", "Lọc theo mức độ: INFO hoặc WARNING.",
                Arrays.stream(IotIncidentSeverity.values()).map(Enum::name).toList()));
    }

    /** Khóa câu hỏi gợi ý hiển thị ở màn chat khi người dùng có công cụ này. */
    @Override
    public List<String> suggestionKeys() {
        return List.of("chatAssistant.dataQuestions.iotIncidents");
    }

    /**
     * Thực thi công cụ: sự cố điện nước do IoT/AI phát hiện chưa xử lý xong (OPEN: mới, ACKNOWLEDGED: đã tiếp nhận): số lượng theo trạng thái và tối đa 20 sự cố mới nhất (phòng, loại, mức độ, thời điểm).
     */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        IotIncidentSeverity severity =
                arguments.text("muc_do") == null ? null : IotIncidentSeverity.valueOf(arguments.text("muc_do"));
        var pageable = PageRequest.of(0, LIMIT, Sort.by(Sort.Direction.DESC, "lastDetectedAt"));
        PageResponse<IotIncidentResponse> open =
                incidentService.searchIncidents(null, IotIncidentStatus.OPEN, severity, pageable);
        PageResponse<IotIncidentResponse> acknowledged =
                incidentService.searchIncidents(null, IotIncidentStatus.ACKNOWLEDGED, severity, pageable);

        List<IotIncidentResponse> incidents = new ArrayList<>(open.content());
        incidents.addAll(acknowledged.content());
        incidents.sort(Comparator.comparing(
                IotIncidentResponse::getLastDetectedAt, Comparator.nullsLast(Comparator.reverseOrder())));

        ArrayNode items = shaper.array();
        incidents.stream().limit(LIMIT).forEach(incident -> {
            ObjectNode item = shaper.pick(incident, List.of(
                    "roomCode", "type", "severity", "status", "riskScore", "firstDetectedAt", "lastDetectedAt",
                    "occurrenceCount"));
            if (incident.getReasons() != null && !incident.getReasons().isEmpty()) {
                item.set("reasons", shaper.tree(incident.getReasons().stream().limit(3).toList()));
            }
            items.add(item);
        });
        ObjectNode data = shaper.object();
        data.put("openCount", open.totalElements());
        data.put("acknowledgedCount", acknowledged.totalElements());
        data.set("incidents", items);
        long total = open.totalElements() + acknowledged.totalElements();
        return ChatAiToolOutput.of(
                data, shaper.table("chatAssistant.data.titles.iotIncidents", SCOPE, COLUMNS, items, total));
    }
}
