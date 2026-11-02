package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * Kết quả một công cụ: {@code data} là JSON tối giản gửi cho model, {@code blocks} là số liệu
 * hiển thị thẳng cho người dùng.
 */
public record ChatAiToolOutput(JsonNode data, List<ChatAiDataBlock> blocks) {
    /** Kết quả công cụ: dữ liệu gửi model và các khối hiển thị cho người dùng. */
    public static ChatAiToolOutput of(JsonNode data, ChatAiDataBlock... blocks) {
        return new ChatAiToolOutput(data, List.of(blocks));
    }
}
