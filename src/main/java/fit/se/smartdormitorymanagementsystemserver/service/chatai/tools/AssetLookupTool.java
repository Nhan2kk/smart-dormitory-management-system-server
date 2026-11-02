package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Công cụ chat AI: tra cứu tài sản theo tòa, phòng, loại và tình trạng. */
@Component
public class AssetLookupTool extends EntityLookupTool {
    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public AssetLookupTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper, reader);
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "tra_cuu_tai_san";
    }

    /** Thực thể dữ liệu công cụ tra cứu. */
    @Override
    protected String entity() {
        return "assets";
    }

    /** Mô tả ngắn công cụ, dùng làm mô tả gửi model. */
    @Override
    protected String summary() {
        return "Tra cứu tài sản theo tòa, phòng, loại và tình trạng; có tổng số theo trạng thái.";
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
                Binding.contains("tu_khoa", "name", "Tên tài sản."),
                Binding.contains("toa", "building", "Tên tòa."),
                Binding.contains("phong", "room", "Mã phòng."),
                Binding.contains("loai", "type", "Loại tài sản."),
                Binding.status("tinh_trang", "condition", "GOOD, DAMAGED, MAINTENANCE."));
    }
}
