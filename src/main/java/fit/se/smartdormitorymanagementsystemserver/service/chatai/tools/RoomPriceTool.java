package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomPriceChangeStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomTypeStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RoomPriceChange;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQueryExecutor;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQuerySpec.Filter;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class RoomPriceTool extends PublicDataChatAiTool {
    private static final int MAX_SCHEDULED = 20;

    private final EntityManager entityManager;

    public RoomPriceTool(ChatAiDataShaper shaper, DatabaseQueryReader reader, EntityManager entityManager) {
        super(shaper, reader);
        this.entityManager = entityManager;
    }

    @Override
    public String name() {
        return "bang_gia_phong";
    }

    @Override
    public String description() {
        return "Bảng giá tháng hiện hành theo loại phòng đang sử dụng và thay đổi giá sắp áp dụng. Giá đã chốt "
                + "của hồ sơ cũ được giữ nguyên. Tổng tính trên toàn dữ liệu, tối đa 20 loại trong bảng.";
    }

    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(ChatAiToolParameter.text("suc_chua", "Sức chứa, số nguyên ví dụ 6", 3, false));
    }

    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        String capacity = arguments.text("suc_chua");
        List<Filter> filters = new ArrayList<>();
        filters.add(new Filter("status", "eq", "ACTIVE"));
        if (capacity != null) filters.add(new Filter("capacity", "eq", capacity));
        StructuredQueryExecutor.Result prices = reader.list("room_types", filters);
        List<Map<String, Object>> scheduled = scheduledChanges(capacity);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", prices.total());
        data.put("items", prices.rows());
        data.put("scheduledTotal", scheduled.size());
        data.put("scheduledPrices", scheduled.stream().limit(MAX_SCHEDULED).toList());
        return ChatAiToolOutput.of(shaper.tree(data), reader.entityTable("room_types", prices));
    }

    private List<Map<String, Object>> scheduledChanges(String capacity) {
        return entityManager.createQuery(
                        "select c from RoomPriceChange c where c.status = :status and c.roomType.status = :active "
                                + "order by c.effectiveFrom, c.createdAt",
                        RoomPriceChange.class)
                .setParameter("status", RoomPriceChangeStatus.SCHEDULED)
                .setParameter("active", RoomTypeStatus.ACTIVE)
                .setHint("jakarta.persistence.query.timeout", 3000)
                .getResultList()
                .stream()
                .filter(change -> capacity == null
                        || String.valueOf(change.getRoomType().getCapacity()).equals(capacity))
                .map(change -> Map.<String, Object>of(
                        "roomType", change.getRoomType().getName(),
                        "newPrice", change.getNewPrice(),
                        "effectiveFrom", change.getEffectiveFrom().toString()))
                .toList();
    }
}
