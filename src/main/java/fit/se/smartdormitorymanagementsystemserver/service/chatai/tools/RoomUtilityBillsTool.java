package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Công cụ chat AI: hóa đơn điện nước theo phòng/kỳ/trạng thái, tổng số và tổng tiền trên toàn bộ hóa đơn khớp lọc. */
@Component
public class RoomUtilityBillsTool extends EntityLookupTool {
    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public RoomUtilityBillsTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper, reader);
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "hoa_don_dien_nuoc_phong";
    }

    /** Thực thể dữ liệu công cụ tra cứu. */
    @Override
    protected String entity() {
        return "room_utility_bills";
    }

    /** Mô tả ngắn công cụ, dùng làm mô tả gửi model. */
    @Override
    protected String summary() {
        return "Hóa đơn điện nước theo phòng/kỳ/trạng thái, tổng số và tổng tiền trên toàn bộ hóa đơn khớp lọc.";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.BILL_READ);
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
                Binding.contains("phong", "roomCode", "Mã phòng."),
                Binding.status("trang_thai", "status", "PENDING, OVERDUE, PAID."),
                Binding.month("ky", "periodFrom", "Kỳ phát hành bắt đầu trong tháng YYYY-MM."));
    }
}
