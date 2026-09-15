package fit.se.smartdormitorymanagementsystemserver.dto.chatai;

import java.util.List;

public record ChatAiMessageResponse(
        String interactionId,
        String conversationId,
        String answer,
        List<CitationResponse> citations,
        boolean grounded,
        boolean outOfScopeAnswer) {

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
