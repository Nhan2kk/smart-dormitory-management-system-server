package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Column;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomTransferStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenanceStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutRequest;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferRequest;
import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceRequest;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomCheckoutRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTransferRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.SupportMaintenanceRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCaller;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCallerResolver;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolException;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@Component
public class PendingRequestsTool extends ManagementChatAiTool {
    private static final int LIMIT = 10;
    private static final PageRequest OLDEST_FIRST =
            PageRequest.of(0, LIMIT, Sort.by(Sort.Direction.ASC, "submittedAt"));
    private static final Map<String, String> KIND_AUTHORITIES = new LinkedHashMap<>(Map.of(
            "chuyen_phong", PermissionCodes.ROOM_TRANSFER_READ,
            "tra_phong", PermissionCodes.ROOM_CHECKOUT_READ,
            "bao_tri", PermissionCodes.MAINTENANCE_READ));
    private static final List<Column> COLUMNS = List.of(
            new Column("kind", "status"), new Column("studentName", "text"), new Column("studentCode", "text"),
            new Column("detail", "text"), new Column("submittedAt", "datetime"));

    private final RoomTransferRequestRepository transferRepository;
    private final RoomCheckoutRequestRepository checkoutRepository;
    private final SupportMaintenanceRequestRepository maintenanceRepository;
    private final ChatAiCallerResolver callerResolver;

    public PendingRequestsTool(
            ChatAiDataShaper shaper,
            RoomTransferRequestRepository transferRepository,
            RoomCheckoutRequestRepository checkoutRepository,
            SupportMaintenanceRequestRepository maintenanceRepository,
            ChatAiCallerResolver callerResolver) {
        super(shaper);
        this.transferRepository = transferRepository;
        this.checkoutRepository = checkoutRepository;
        this.maintenanceRepository = maintenanceRepository;
        this.callerResolver = callerResolver;
    }

    @Override
    public String name() {
        return "yeu_cau_dang_cho";
    }

    @Override
    public String description() {
        return "Yêu cầu của sinh viên đang chờ tiếp nhận (trạng thái PENDING): chuyen_phong (chuyển phòng), "
                + "tra_phong (trả phòng), bao_tri (hỗ trợ/bảo trì). Trả số lượng mỗi loại và tối đa 10 yêu cầu "
                + "cũ nhất mỗi loại. Chỉ gồm các loại tài khoản được cấp quyền xem.";
    }

    @Override
    public Set<String> requiredAuthorities() {
        return Set.copyOf(KIND_AUTHORITIES.values());
    }

    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(ChatAiToolParameter.oneOf(
                "loai", "Loại yêu cầu, mặc định tat_ca.", List.of("chuyen_phong", "tra_phong", "bao_tri", "tat_ca")));
    }

    @Override
    public List<String> suggestionKeys() {
        return List.of("chatAssistant.dataQuestions.pendingRequests");
    }

    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        ChatAiCaller caller = callerResolver.current();
        String requested = arguments.text("loai") == null ? "tat_ca" : arguments.text("loai");
        List<String> kinds = "tat_ca".equals(requested)
                ? KIND_AUTHORITIES.keySet().stream().filter(kind -> caller.has(KIND_AUTHORITIES.get(kind))).toList()
                : List.of(requested);
        if (kinds.isEmpty() || kinds.stream().anyMatch(kind -> !caller.has(KIND_AUTHORITIES.get(kind)))) {
            throw new ChatAiToolException("Tài khoản chưa được cấp quyền xem loại yêu cầu này.");
        }

        ObjectNode counts = shaper.object();
        ArrayNode items = shaper.array();
        long total = 0;
        for (String kind : kinds) {
            // Truy vấn thẳng repository: hàm search của service có nhánh tự tất toán/tự hoàn tất (ghi dữ liệu).
            long count = switch (kind) {
                case "chuyen_phong" -> {
                    Page<RoomTransferRequest> page = transferRepository.findAll(
                            hasStatus(RoomTransferStatus.PENDING), OLDEST_FIRST);
                    page.forEach(request -> items.add(item(kind, request.getStudentName(), request.getStudentCode(),
                            join(name(request.getCurrentBuilding()), code(request.getCurrentRoom())) + " → "
                                    + join(name(request.getDesiredBuilding()), code(request.getDesiredRoom())),
                            request.getSubmittedAt())));
                    yield page.getTotalElements();
                }
                case "tra_phong" -> {
                    Page<RoomCheckoutRequest> page = checkoutRepository.findAll(
                            hasStatus(RoomCheckoutStatus.PENDING), OLDEST_FIRST);
                    page.forEach(request -> items.add(item(kind, request.getStudentName(), request.getStudentCode(),
                            join(name(request.getBuilding()), code(request.getRoom())), request.getSubmittedAt())));
                    yield page.getTotalElements();
                }
                default -> {
                    Page<SupportMaintenanceRequest> page = maintenanceRepository.findAll(
                            hasStatus(SupportMaintenanceStatus.PENDING), OLDEST_FIRST);
                    page.forEach(request -> items.add(item(kind, request.getStudentName(), request.getStudentCode(),
                            join(join(name(request.getBuilding()), code(request.getRoom())), request.getTitle()),
                            request.getSubmittedAt())));
                    yield page.getTotalElements();
                }
            };
            counts.put(kind, count);
            total += count;
        }
        ObjectNode data = shaper.object();
        data.set("pendingCounts", counts);
        data.set("items", items);
        return ChatAiToolOutput.of(
                data, shaper.table("chatAssistant.data.titles.pendingRequests", SCOPE, COLUMNS, items, total));
    }

    private ObjectNode item(String kind, String studentName, String studentCode, String detail, OffsetDateTime at) {
        ObjectNode item = shaper.object();
        item.put("kind", kind);
        item.put("studentName", studentName);
        item.put("studentCode", studentCode);
        item.put("detail", truncate(detail));
        item.set("submittedAt", shaper.tree(at));
        return item;
    }

    private static <T> Specification<T> hasStatus(Enum<?> status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    private static String name(Building building) {
        return building == null ? null : building.getName();
    }

    private static String code(Room room) {
        return room == null ? null : room.getCode();
    }

    private static String join(String left, String right) {
        if (left == null || left.isBlank()) return right == null ? "" : right;
        if (right == null || right.isBlank()) return left;
        return left + " · " + right;
    }

    private static String truncate(String value) {
        if (value == null) return null;
        String compact = value.replaceAll("\\s+", " ").trim();
        return compact.length() <= 100 ? compact : compact.substring(0, 100) + "…";
    }
}
