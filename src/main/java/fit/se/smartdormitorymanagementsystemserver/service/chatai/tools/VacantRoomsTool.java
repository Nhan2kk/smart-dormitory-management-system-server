package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Column;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Công cụ chat AI: các phòng còn giường trống (trạng thái giường AVAILABLE), lọc theo tên tòa và giới tính của tầng.
 */
@Component
public class VacantRoomsTool extends ManagementChatAiTool {
    private static final int LIMIT = 20;
    private static final List<Column> COLUMNS = List.of(
            new Column("buildingName", "text"), new Column("code", "text"), new Column("type", "text"),
            new Column("gender", "status"), new Column("availableBeds", "number"), new Column("price", "money"));

    private final BedRepository bedRepository;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public VacantRoomsTool(ChatAiDataShaper shaper, BedRepository bedRepository) {
        super(shaper);
        this.bedRepository = bedRepository;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "tim_phong_trong";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Các phòng còn giường trống (trạng thái giường AVAILABLE), lọc theo tên tòa và giới tính "
                + "của tầng; trả tổng số phòng còn chỗ và tổng giường trống trên toàn bộ dữ liệu, kèm tối đa 20 "
                + "phòng nhiều giường trống nhất (roomsListed là số phòng có trong danh sách).";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.FACILITY_READ);
    }

    /** Tham số model được truyền khi gọi công cụ. */
    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(
                ChatAiToolParameter.text("toa", "Tên hoặc một phần tên tòa nhà, ví dụ A1.", 50, false),
                ChatAiToolParameter.oneOf("gioi_tinh", "Giới tính của tầng: male hoặc female.",
                        List.of("male", "female")));
    }

    /** Khóa câu hỏi gợi ý hiển thị ở màn chat khi người dùng có công cụ này. */
    @Override
    public List<String> suggestionKeys() {
        return List.of("chatAssistant.dataQuestions.vacantRooms");
    }

    /**
     * Thực thi công cụ: các phòng còn giường trống (trạng thái giường AVAILABLE), lọc theo tên tòa và giới tính của tầng.
     */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        String building = arguments.text("toa") == null ? null : arguments.text("toa").toLowerCase(Locale.ROOT);
        String gender = arguments.text("gioi_tinh");

        // Tổng được tính từ truy vấn gộp trên toàn bộ giường trống: không cắt theo số trang.
        List<VacantRoom> matches = bedRepository.countBedsByRoomWithStatus(BedStatus.AVAILABLE).stream()
                .map(VacantRoom::from)
                .filter(room -> building == null
                        || (room.buildingName() != null
                                && room.buildingName().toLowerCase(Locale.ROOT).contains(building)))
                .filter(room -> gender == null || gender.equals(room.gender()))
                .sorted(Comparator.comparingLong(VacantRoom::availableBeds).reversed()
                        .thenComparing(VacantRoom::code, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        // Chỉ danh sách hiển thị bị giới hạn; tổng luôn là số đầy đủ.
        ArrayNode items = shaper.array();
        matches.stream().limit(LIMIT).forEach(room -> items.add(shaper.tree(room)));
        ObjectNode data = shaper.object();
        data.put("roomsWithVacancy", matches.size());
        data.put("vacantBeds", matches.stream().mapToLong(VacantRoom::availableBeds).sum());
        data.put("roomsListed", items.size());
        data.set("rooms", items);
        return ChatAiToolOutput.of(
                data, shaper.table("chatAssistant.data.titles.vacantRooms", SCOPE, COLUMNS, items, matches.size()));
    }

    /** Một phòng còn giường trống, dựng từ dòng của truy vấn gộp. */
    record VacantRoom(
            String code, String buildingName, String floorName, String gender, String type, BigDecimal price,
            long availableBeds) {
        /** Phòng còn chỗ từ một dòng kết quả truy vấn. */
        static VacantRoom from(Object[] row) {
            return new VacantRoom(
                    (String) row[0],
                    (String) row[1],
                    (String) row[2],
                    row[3] instanceof Gender value ? value.toWireValue() : null,
                    (String) row[4],
                    (BigDecimal) row[5],
                    ((Number) row[6]).longValue());
        }
    }
}
