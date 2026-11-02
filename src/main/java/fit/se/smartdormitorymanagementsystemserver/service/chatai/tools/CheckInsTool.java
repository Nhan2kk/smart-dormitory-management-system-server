package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Công cụ chat AI: lượt nhận phòng, trạng thái và ngày nhận phòng thực tế. */
@Component
public class CheckInsTool extends EntityLookupTool {
    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public CheckInsTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper, reader);
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "nhan_phong";
    }

    /** Thực thể dữ liệu công cụ tra cứu. */
    @Override
    protected String entity() {
        return "check_ins";
    }

    /** Mô tả ngắn công cụ, dùng làm mô tả gửi model. */
    @Override
    protected String summary() {
        return "Lượt nhận phòng, trạng thái và ngày nhận phòng thực tế.";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.CHECK_IN_READ);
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
                Binding.date("tu_ngay", "actualCheckInDate", "gte"),
                Binding.date("den_ngay", "actualCheckInDate", "lte"),
                Binding.status("trang_thai", "status", "Trạng thái nhận phòng."));
    }
}
