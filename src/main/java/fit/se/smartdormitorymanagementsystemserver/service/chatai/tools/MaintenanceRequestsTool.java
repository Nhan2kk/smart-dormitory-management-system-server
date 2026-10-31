package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class MaintenanceRequestsTool extends EntityLookupTool {
    public MaintenanceRequestsTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper, reader);
    }

    @Override
    public String name() {
        return "yeu_cau_bao_tri";
    }

    @Override
    protected String entity() {
        return "maintenance_requests";
    }

    @Override
    protected String summary() {
        return "Tra cứu yêu cầu bảo trì theo tòa, phòng, trạng thái và ưu tiên. Tổng theo trạng thái trên toàn bộ dữ liệu.";
    }

    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.MAINTENANCE_READ);
    }

    @Override
    public String dataSourceId() {
        return ChatAiDataSources.MANAGEMENT_DATA;
    }

    @Override
    protected List<Binding> bindings() {
        return List.of(
                Binding.contains("toa", "building", "Tên tòa."),
                Binding.contains("phong", "room", "Mã phòng."),
                Binding.status("trang_thai", "status", "Trạng thái yêu cầu."),
                Binding.status("uu_tien", "priority", "Mức ưu tiên."));
    }
}
