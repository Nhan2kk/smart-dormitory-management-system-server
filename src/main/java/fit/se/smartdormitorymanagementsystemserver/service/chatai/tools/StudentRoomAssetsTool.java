package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQueryExecutor;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class StudentRoomAssetsTool extends StudentChatAiTool {
    private final DatabaseQueryReader reader;

    public StudentRoomAssetsTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper);
        this.reader = reader;
    }

    @Override
    public String name() {
        return "tai_san_phong_toi";
    }

    @Override
    public String description() {
        return "Tài sản trong phòng hiện tại của chính sinh viên đang hỏi; chỉ đọc theo giường OCCUPIED lấy từ "
                + "phiên đăng nhập, không nhận mã sinh viên/phòng. Tổng trên toàn phòng; hiển thị tối đa 20 tài sản.";
    }

    @Override
    public Set<String> requiredAuthorities() {
        return Set.of();
    }

    @Override
    public String dataSourceId() {
        return ChatAiDataSources.FACILITY_DATA;
    }

    @Override
    public List<String> suggestionKeys() {
        return List.of("chatDatabase.questions." + name());
    }

    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        // Phạm vi "@room" của thực thể assets tự giới hạn theo phòng sinh viên đang ở.
        StructuredQueryExecutor.Result result = reader.list("assets", List.of());
        return ChatAiToolOutput.of(shaper.tree(result), reader.entityTable("assets", result));
    }
}
