package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Công cụ chat AI: lịch sử bảo trì tài sản và tổng chi phí. */
@Component
public class AssetMaintenanceTool extends EntityLookupTool {
    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public AssetMaintenanceTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper, reader);
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "lich_su_bao_tri_tai_san";
    }

    /** Thực thể dữ liệu công cụ tra cứu. */
    @Override
    protected String entity() {
        return "asset_maintenance";
    }

    /** Mô tả ngắn công cụ, dùng làm mô tả gửi model. */
    @Override
    protected String summary() {
        return "Lịch sử bảo trì tài sản và tổng chi phí.";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.ASSET_READ);
    }

    /** Nguồn dữ liệu (bật/tắt ở trang cấu hình chat AI) của công cụ. */
    @Override
    public String dataSourceId() {
        return ChatAiDataSources.FACILITY_DATA;
    }

    /** Ánh xạ tham số công cụ sang điều kiện lọc của thực thể. */
    @Override
    protected List<Binding> bindings() {
        return List.of(
                Binding.contains("ma_tai_san", "assetCode", "Mã tài sản."),
                Binding.date("tu_ngay", "maintenanceDate", "gte"),
                Binding.date("den_ngay", "maintenanceDate", "lte"));
    }
}
