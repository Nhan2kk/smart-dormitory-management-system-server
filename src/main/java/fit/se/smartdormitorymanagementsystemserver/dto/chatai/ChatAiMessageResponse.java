package fit.se.smartdormitorymanagementsystemserver.dto.chatai;

import java.util.List;

/**
 * @param dataAnswer câu trả lời dựa trên dữ liệu hệ thống (công cụ tra cứu), không phải nội quy
 * @param dataScope  personal | management khi người hỏi có công cụ tra cứu dữ liệu; null nếu không
 * @param dataBlocks số liệu Spring Boot dựng trực tiếp từ kết quả công cụ để hiển thị kèm câu trả lời
 */
public record ChatAiMessageResponse(
        String interactionId,
        String conversationId,
        String answer,
        List<CitationResponse> citations,
        boolean grounded,
        boolean outOfScopeAnswer,
        boolean dataAnswer,
        String dataScope,
        List<ChatAiDataBlock> dataBlocks) {

    /** Câu trả lời không kèm khối dữ liệu. */
    public ChatAiMessageResponse(
            String interactionId,
            String conversationId,
            String answer,
            List<CitationResponse> citations,
            boolean grounded,
            boolean outOfScopeAnswer) {
        this(interactionId, conversationId, answer, citations, grounded, outOfScopeAnswer, false, null, List.of());
    }

    /** Trích dẫn nguồn (văn bản nội quy) của câu trả lời. */
    public record CitationResponse(
            String sourceId,
            String documentId,
            int documentVersion,
            String filename,
            String excerpt,
            double score,
            Integer pageNumber,
            String section) {}
}
