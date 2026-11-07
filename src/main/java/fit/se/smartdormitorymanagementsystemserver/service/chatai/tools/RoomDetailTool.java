package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCaller;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQueryExecutor;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQuerySpec.Filter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Công cụ chat AI: chi tiết phòng theo mã: loại, giá, sức chứa, giường/người ở. */
@Component
public class RoomDetailTool extends ManagementChatAiTool {
    private final DatabaseQueryReader reader;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public RoomDetailTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper);
        this.reader = reader;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "chi_tiet_phong";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Chi tiết phòng theo mã: loại, giá, sức chứa, giường/người ở. Tài sản và thiết bị IoT chỉ kèm "
                + "khi người hỏi có quyền xem vùng đó. Không trả thông tin liên hệ.";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.ROOM_READ);
    }

    /** Nguồn dữ liệu (bật/tắt ở trang cấu hình chat AI) của công cụ. */
    @Override
    public String dataSourceId() {
        return ChatAiDataSources.FACILITY_DATA;
    }

    /** Tham số model được truyền khi gọi công cụ. */
    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(ChatAiToolParameter.text("ma_phong", "Mã phòng chính xác", 30, true));
    }

    /** Khóa câu hỏi gợi ý hiển thị ở màn chat khi người dùng có công cụ này. */
    @Override
    public List<String> suggestionKeys() {
        return List.of("chatDatabase.questions." + name());
    }

    /** Thực thi công cụ: chi tiết phòng theo mã: loại, giá, sức chứa, giường/người ở. */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        String code = arguments.text("ma_phong");
        ChatAiCaller caller = reader.caller();
        Map<String, Object> data = new LinkedHashMap<>();
        List<ChatAiDataBlock> blocks = new ArrayList<>();

        StructuredQueryExecutor.Result room = reader.list("rooms", List.of(new Filter("code", "eq", code)));
        StructuredQueryExecutor.Result beds = reader.list("beds", List.of(new Filter("room", "eq", code)));
        data.put("room", room.rows());
        data.put("beds", beds.rows());
        data.put("totalBeds", beds.total());
        blocks.add(reader.entityTable("rooms", room));
        blocks.add(reader.entityTable("beds", beds));

        // Tài sản/thiết bị là vùng dữ liệu có quyền riêng: chỉ kèm khi người hỏi được xem.
        if (caller.has(PermissionCodes.ASSET_READ)) {
            StructuredQueryExecutor.Result assets =
                    reader.list("assets", List.of(new Filter("room", "eq", code)));
            data.put("assets", assets.rows());
            data.put("totalAssets", assets.total());
            blocks.add(reader.entityTable("assets", assets));
        }
        if (caller.has(PermissionCodes.UTILITY_INFO_READ)) {
            StructuredQueryExecutor.Result devices =
                    reader.list("iot_devices", List.of(new Filter("room", "eq", code)));
            data.put("devices", devices.rows());
            data.put("totalDevices", devices.total());
            blocks.add(reader.entityTable("iot_devices", devices));
        }
        return new ChatAiToolOutput(shaper.tree(data), blocks);
    }
}
