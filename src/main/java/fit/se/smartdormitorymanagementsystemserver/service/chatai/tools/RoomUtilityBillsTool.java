package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class RoomUtilityBillsTool extends EntityLookupTool {
    public RoomUtilityBillsTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper, reader);
    }

    @Override
    public String name() {
        return "hoa_don_dien_nuoc_phong";
    }

    @Override
    protected String entity() {
        return "room_utility_bills";
    }

    @Override
    protected String summary() {
        return "Hóa đơn điện nước theo phòng/kỳ/trạng thái, tổng số và tổng tiền trên toàn bộ hóa đơn khớp lọc.";
    }

    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.BILL_READ);
    }

    @Override
    public String dataSourceId() {
        return ChatAiDataSources.MANAGEMENT_DATA;
    }

    @Override
    protected List<Binding> bindings() {
        return List.of(
                Binding.contains("phong", "roomCode", "Mã phòng."),
                Binding.status("trang_thai", "status", "PENDING, OVERDUE, PAID."),
                Binding.month("ky", "periodFrom", "Kỳ phát hành bắt đầu trong tháng YYYY-MM."));
    }
}
