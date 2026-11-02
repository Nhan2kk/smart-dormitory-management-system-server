package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQueryExecutor;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Công cụ chat AI: tài sản trong phòng hiện tại của chính sinh viên đang hỏi. */
@Component
public class StudentRoomAssetsTool extends StudentChatAiTool {
    private final DatabaseQueryReader reader;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public StudentRoomAssetsTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper);
        this.reader = reader;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "tai_san_phong_toi";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Tài sản trong phòng hiện tại của chính sinh viên đang hỏi; chỉ đọc theo giường OCCUPIED lấy từ "
                + "phiên đăng nhập, không nhận mã sinh viên/phòng. Tổng trên toàn phòng; hiển thị tối đa 20 tài sản.";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of();
    }

    /** Nguồn dữ liệu (bật/tắt ở trang cấu hình chat AI) của công cụ. */
    @Override
    public String dataSourceId() {
        return ChatAiDataSources.FACILITY_DATA;
    }

    /** Khóa câu hỏi gợi ý hiển thị ở màn chat khi người dùng có công cụ này. */
    @Override
    public List<String> suggestionKeys() {
        return List.of("chatDatabase.questions." + name());
    }

    /** Thực thi công cụ: tài sản trong phòng hiện tại của chính sinh viên đang hỏi. */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        // Phạm vi "@room" của thực thể assets tự giới hạn theo phòng sinh viên đang ở.
        StructuredQueryExecutor.Result result = reader.list("assets", List.of());
        return ChatAiToolOutput.of(shaper.tree(result), reader.entityTable("assets", result));
    }
}
