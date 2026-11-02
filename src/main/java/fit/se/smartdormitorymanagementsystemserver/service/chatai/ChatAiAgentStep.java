package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageResponse.CitationResponse;
import java.util.List;

/**
 * Một bước của AI service: hoặc đề nghị gọi công cụ ({@code tool_calls}), hoặc đã có câu trả lời.
 *
 * @param intent DATA (tra cứu dữ liệu) | REGULATION (nội quy, RAG) | GENERAL
 */
public record ChatAiAgentStep(
        String status,
        String conversationId,
        String intent,
        String turnId,
        List<ChatAiToolExecutor.Call> toolCalls,
        String answer,
        String interactionId,
        List<CitationResponse> citations,
        boolean grounded,
        boolean outOfScopeAnswer,
        boolean dataAnswer) {

    /** Model yêu cầu gọi công cụ ở bước này. */
    public boolean needsTools() {
        return "tool_calls".equals(status) && toolCalls != null && !toolCalls.isEmpty();
    }

    /** Câu hỏi được model phân loại là hỏi dữ liệu. */
    public boolean isDataIntent() {
        return "DATA".equals(intent);
    }
}
