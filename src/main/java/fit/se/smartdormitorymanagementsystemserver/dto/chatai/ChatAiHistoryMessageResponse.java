package fit.se.smartdormitorymanagementsystemserver.dto.chatai;

import java.time.Instant;
import java.util.List;

/** Một lượt hỏi đáp đã lưu: câu hỏi, câu trả lời (đã áp quy tắc trả lời dự phòng), trích dẫn và đánh giá. */
public record ChatAiHistoryMessageResponse(
        String interactionId,
        String question,
        String answer,
        List<ChatAiMessageResponse.CitationResponse> citations,
        boolean grounded,
        Integer feedbackRating,
        Instant createdAt) {}
