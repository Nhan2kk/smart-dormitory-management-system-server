package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQueryExecutor;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQuerySpec.Filter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class FacilityStatisticsTool extends ManagementChatAiTool {
    private final DatabaseQueryReader reader;

    public FacilityStatisticsTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper);
        this.reader = reader;
    }

    @Override
    public String name() {
        return "thong_ke_co_so_vat_chat";
    }

    @Override
    public String description() {
        return "Thống kê toàn bộ tòa/tầng/phòng/giường và tỷ lệ lấp đầy; tổng không tính trên trang đã cắt, "
                + "bảng tối đa 50 tòa.";
    }

    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.FACILITY_READ);
    }

    @Override
    public String dataSourceId() {
        return ChatAiDataSources.FACILITY_DATA;
    }

    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(ChatAiToolParameter.text("toa", "Tên tòa (tùy chọn)", 100, false));
    }

    @Override
    public List<String> suggestionKeys() {
        return List.of("chatDatabase.questions." + name());
    }

    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        String building = arguments.text("toa");
        List<Filter> byBuilding = buildingFilter(building, "building");

        long buildings = reader.count("buildings", buildingFilter(building, "name"), null).total();
        long floors = reader.count("floors", byBuilding, null).total();
        long rooms = reader.count("rooms", byBuilding, null).total();
        StructuredQueryExecutor.Result beds = reader.count("beds", byBuilding, "building");
        List<Filter> occupiedFilter = new ArrayList<>(byBuilding);
        occupiedFilter.add(new Filter("status", "eq", "OCCUPIED"));
        StructuredQueryExecutor.Result occupied = reader.count("beds", occupiedFilter, "building");

        List<Map<String, Object>> rows = buildingRows(beds, occupied);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("totalBuildings", buildings);
        data.put("totalFloors", floors);
        data.put("totalRooms", rooms);
        data.put("totalBeds", beds.total());
        data.put("occupiedBeds", occupied.total());
        data.put("occupancyRate", occupancyRate(occupied.total(), beds.total()));
        data.put("groups", rows);
        data.put("truncated", beds.truncated());
        return ChatAiToolOutput.of(shaper.tree(data), reader.table("facilities", rows, rows.size()));
    }

    private static List<Map<String, Object>> buildingRows(
            StructuredQueryExecutor.Result beds, StructuredQueryExecutor.Result occupied) {
        Map<Object, Object> occupiedByBuilding = new HashMap<>();
        occupied.groups().forEach(group -> occupiedByBuilding.put(group.get("group"), group.get("value")));
        return beds.groups().stream().map(group -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("building", group.get("group"));
            row.put("totalBeds", group.get("value"));
            row.put("occupiedBeds", occupiedByBuilding.getOrDefault(group.get("group"), 0L));
            return row;
        }).toList();
    }

    private static BigDecimal occupancyRate(long occupied, long total) {
        if (total == 0) return BigDecimal.ZERO;
        return BigDecimal.valueOf(occupied * 100.0 / total).setScale(2, RoundingMode.HALF_UP);
    }

    private static List<Filter> buildingFilter(String building, String field) {
        return building == null ? List.of() : List.of(new Filter(field, "contains", building));
    }
}
