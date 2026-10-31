package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class AssetMaintenanceTool extends EntityLookupTool {
    public AssetMaintenanceTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper, reader);
    }

    @Override
    public String name() {
        return "lich_su_bao_tri_tai_san";
    }

    @Override
    protected String entity() {
        return "asset_maintenance";
    }

    @Override
    protected String summary() {
        return "Lịch sử bảo trì tài sản và tổng chi phí.";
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
                Binding.contains("ma_tai_san", "assetCode", "Mã tài sản."),
                Binding.date("tu_ngay", "maintenanceDate", "gte"),
                Binding.date("den_ngay", "maintenanceDate", "lte"));
    }
}
