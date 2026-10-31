package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class AssetLookupTool extends EntityLookupTool {
    public AssetLookupTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper, reader);
    }

    @Override
    public String name() {
        return "tra_cuu_tai_san";
    }

    @Override
    protected String entity() {
        return "assets";
    }

    @Override
    protected String summary() {
        return "Tra cứu tài sản theo tòa, phòng, loại và tình trạng; có tổng số theo trạng thái.";
    }

    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.ASSET_READ);
    }

    @Override
    public String dataSourceId() {
        return ChatAiDataSources.FACILITY_DATA;
    }

    @Override
    protected List<Binding> bindings() {
        return List.of(
                Binding.contains("tu_khoa", "name", "Tên tài sản."),
                Binding.contains("toa", "building", "Tên tòa."),
                Binding.contains("phong", "room", "Mã phòng."),
                Binding.contains("loai", "type", "Loại tài sản."),
                Binding.status("tinh_trang", "condition", "GOOD, DAMAGED, MAINTENANCE."));
    }
}
