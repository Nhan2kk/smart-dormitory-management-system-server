package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Column;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Stat;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.Bill;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.Search;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.ResidencyRecordService;
import fit.se.smartdormitorymanagementsystemserver.service.RoomUtilityService;
import fit.se.smartdormitorymanagementsystemserver.service.StudentUtilitiesService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Công cụ chat AI: điện nước của phòng sinh viên đang hỏi ĐANG Ở (không gồm phòng đã chuyển đi): hóa đơn điện nước của phòng có kỳ tính tiền nằm trong tháng được chọn, hóa đơn gần nhất của phòng và số đo tiêu thụ ước tính của phòng trong tháng đó.
 */
@Component
public class StudentRoomUtilityTool extends StudentChatAiTool {
    private static final Logger log = LoggerFactory.getLogger(StudentRoomUtilityTool.class);
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int LIMIT = 6;
    private static final List<String> BILL_FIELDS = List.of(
            "roomCode", "periodFrom", "periodTo", "electricityKwh", "waterM3", "amount", "status", "dueAt", "paidAt");
    private static final List<String> USAGE_FIELDS = List.of(
            "electricityConsumption", "waterConsumption", "electricityEstimatedCost", "waterEstimatedCost",
            "electricityPriceStatus", "waterPriceStatus");
    private static final List<Column> COLUMNS = List.of(
            new Column("periodTo", "date"), new Column("electricityKwh", "number"),
            new Column("waterM3", "number"), new Column("amount", "money"), new Column("status", "status"));

    private final CurrentUserService currentUserService;
    private final ResidencyRecordService residencyRecordService;
    private final RoomUtilityService roomUtilityService;
    private final StudentUtilitiesService studentUtilitiesService;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public StudentRoomUtilityTool(
            ChatAiDataShaper shaper,
            CurrentUserService currentUserService,
            ResidencyRecordService residencyRecordService,
            RoomUtilityService roomUtilityService,
            StudentUtilitiesService studentUtilitiesService) {
        super(shaper);
        this.currentUserService = currentUserService;
        this.residencyRecordService = residencyRecordService;
        this.roomUtilityService = roomUtilityService;
        this.studentUtilitiesService = studentUtilitiesService;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "xem_dien_nuoc_phong";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Điện nước của phòng sinh viên đang hỏi ĐANG Ở (không gồm phòng đã chuyển đi): hóa đơn điện "
                + "nước của phòng có kỳ tính tiền nằm trong tháng được chọn, hóa đơn gần nhất của phòng và số "
                + "đo tiêu thụ ước tính của phòng trong tháng đó.";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.BILL_READ);
    }

    /** Tham số model được truyền khi gọi công cụ. */
    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(ChatAiToolParameter.month(
                "thang", "Tháng cần xem dạng YYYY-MM; bỏ trống là tháng hiện tại."));
    }

    /** Khóa câu hỏi gợi ý hiển thị ở màn chat khi người dùng có công cụ này. */
    @Override
    public List<String> suggestionKeys() {
        return List.of("chatAssistant.dataQuestions.myUtilities");
    }

    /**
     * Thực thi công cụ: điện nước của phòng sinh viên đang hỏi ĐANG Ở (không gồm phòng đã chuyển đi): hóa đơn điện nước của phòng có kỳ tính tiền nằm trong tháng được chọn, hóa đơn gần nhất của phòng và số đo tiêu thụ ước tính của phòng trong tháng đó.
     */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        YearMonth requested = arguments.month("thang");
        YearMonth month = requested == null ? YearMonth.now(VIETNAM) : requested;
        ObjectNode data = shaper.object();
        data.put("month", month.toString());

        ResidencyRecordResponse residency = currentResidency();
        if (residency == null || residency.roomId() == null) {
            data.putNull("currentRoom");
            data.put("note", "Sinh viên chưa có phòng hiện tại nên không có dữ liệu điện nước.");
            return ChatAiToolOutput.of(data);
        }
        data.put("currentRoom", residency.roomCode());

        // Chỉ hóa đơn của phòng đang ở: số đo tiêu thụ cũng lấy theo phòng này, không trộn phòng cũ.
        List<Bill> roomBills = new ArrayList<>(roomUtilityService.search(new Search(residency.roomId(), false)));
        roomBills.removeIf(bill -> !residency.roomId().equals(bill.roomId()));
        roomBills.sort(Comparator.comparing(Bill::periodTo, Comparator.nullsLast(Comparator.reverseOrder())));
        Instant start = month.atDay(1).atStartOfDay(VIETNAM).toInstant();
        Instant end = month.plusMonths(1).atDay(1).atStartOfDay(VIETNAM).toInstant();
        List<Bill> monthBills = roomBills.stream()
                .filter(bill -> bill.periodFrom() != null && bill.periodTo() != null
                        && bill.periodFrom().isBefore(end) && bill.periodTo().isAfter(start))
                .limit(LIMIT)
                .toList();

        ArrayNode items = shaper.pickAll(monthBills, BILL_FIELDS);
        data.set("billsInMonth", items);
        if (roomBills.isEmpty()) data.putNull("latestBill");
        else data.set("latestBill", shaper.pick(roomBills.getFirst(), BILL_FIELDS));
        JsonNode usage = usage(month);
        data.set("usage", usage);

        List<ChatAiDataBlock> blocks = new ArrayList<>();
        if (usage != null && !usage.isEmpty()) {
            blocks.add(ChatAiDataBlock.stats("chatAssistant.data.titles.utilityUsage", SCOPE, List.of(
                    new Stat("electricityConsumption", number(usage, "electricityConsumption"), "number"),
                    new Stat("waterConsumption", number(usage, "waterConsumption"), "number"),
                    new Stat("electricityEstimatedCost", number(usage, "electricityEstimatedCost"), "money"),
                    new Stat("waterEstimatedCost", number(usage, "waterEstimatedCost"), "money"))));
        }
        if (!items.isEmpty()) {
            blocks.add(shaper.table("chatAssistant.data.titles.utilityBills", SCOPE, COLUMNS, items, items.size()));
        }
        return new ChatAiToolOutput(data, blocks);
    }

    /** Hồ sơ cư trú hiện tại của sinh viên đang hỏi. */
    private ResidencyRecordResponse currentResidency() {
        try {
            return residencyRecordService.getCurrentOrThrow(currentUserService.getCurrentStudent().getId());
        } catch (ApiException exception) {
            if (exception.getStatus() == HttpStatus.NOT_FOUND) return null;
            throw exception;
        }
    }

    /** Điện nước của phòng sinh viên trong tháng (từ IoT Service). */
    private JsonNode usage(YearMonth month) {
        try {
            JsonNode raw = shaper.readTree(studentUtilitiesService.getMyUtilities(month.toString()));
            return shaper.pick(raw, USAGE_FIELDS);
        } catch (RuntimeException exception) {
            // IoT service không phản hồi hoặc chưa có phòng: vẫn trả hóa đơn đã có.
            log.info("Chat AI could not load monthly usage: {}", exception.getMessage());
            return null;
        }
    }

    /** Giá trị số của trường JSON; không có thì null. */
    private static Object number(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || !value.isNumber() ? null : value.numberValue();
    }
}
