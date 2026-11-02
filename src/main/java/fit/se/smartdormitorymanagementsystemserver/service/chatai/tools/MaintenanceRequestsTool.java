package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Công cụ chat AI: tra cứu yêu cầu bảo trì theo tòa, phòng, trạng thái và ưu tiên. */
@Component
public class MaintenanceRequestsTool extends EntityLookupTool {
    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public MaintenanceRequestsTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper, reader);
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "yeu_cau_bao_tri";
    }

    /** Thực thể dữ liệu công cụ tra cứu. */
    @Override
    protected String entity() {
        return "maintenance_requests";
    }

    /** Mô tả ngắn công cụ, dùng làm mô tả gửi model. */
    @Override
    protected String summary() {
        return "Tra cứu yêu cầu bảo trì theo tòa, phòng, trạng thái và ưu tiên. Tổng theo trạng thái trên toàn bộ dữ liệu.";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.MAINTENANCE_READ);
    }

    /** Nguồn dữ liệu (bật/tắt ở trang cấu hình chat AI) của công cụ. */
    @Override
    public String dataSourceId() {
        return ChatAiDataSources.MANAGEMENT_DATA;
    }

    /** Ánh xạ tham số công cụ sang điều kiện lọc của thực thể. */
    @Override
    protected List<Binding> bindings() {
        return List.of(
                Binding.contains("toa", "building", "Tên tòa."),
                Binding.contains("phong", "room", "Mã phòng."),
                Binding.status("trang_thai", "status", "Trạng thái yêu cầu."),
                Binding.status("uu_tien", "priority", "Mức ưu tiên."));
    }
}
