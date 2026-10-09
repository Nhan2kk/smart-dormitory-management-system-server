package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiHistoryMessageResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChatHistoryServiceTests {
    private final ChatHistoryRepository repository = mock(ChatHistoryRepository.class);
    private final CurrentUserService currentUserService = mock(CurrentUserService.class);
    private final ChatAiConfigurationService configurationService = mock(ChatAiConfigurationService.class);
    private final ChatAiConfiguration configuration = new ChatAiConfiguration();
    private final ChatHistoryService service = new ChatHistoryService(repository, currentUserService, configurationService);

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId("user-1");
        when(currentUserService.requireCurrentUser()).thenReturn(user);
        configuration.setFallbackMessage("Liên hệ BQL");
        configuration.setAllowOutOfScope(false);
        when(configurationService.getRuntimeConfiguration()).thenReturn(configuration);
    }

    /** Dữ liệu đúng dạng AI service lưu trong collection `interactions`. */
    private static Document interaction(String id, String question, String answer, boolean grounded, Document feedback) {
        return new Document("interaction_id", id)
                .append("conversation_id", "conv-1")
                .append("user_id", "user-1")
                .append("question", question)
                .append("answer", answer)
                .append("grounded", grounded)
                .append("retrieved_context", List.of(new Document("chunk_id", "chunk-1").append("score", 0.82)))
                .append("feedback", feedback)
                .append("created_at", Date.from(Instant.parse("2026-10-09T03:00:00Z")));
    }

    @Test
    void conversationsMapGroupedRows() {
        when(repository.conversations("user-1")).thenReturn(List.of(new Document("_id", "conv-1")
                .append("title", "Giờ đóng cửa?")
                .append("createdAt", Date.from(Instant.parse("2026-10-08T03:00:00Z")))
                .append("updatedAt", Date.from(Instant.parse("2026-10-09T03:00:00Z")))
                .append("messageCount", 2)));

        var result = service.conversations();

        assertEquals(1, result.size());
        assertEquals("conv-1", result.get(0).id());
        assertEquals("Giờ đóng cửa?", result.get(0).title());
        assertEquals(2, result.get(0).messageCount());
        assertEquals(Instant.parse("2026-10-09T03:00:00Z"), result.get(0).updatedAt());
    }

    @Test
    void messagesRebuildCitationsAndApplyFallbackRule() {
        when(repository.messages("user-1", "conv-1")).thenReturn(List.of(
                interaction("i-1", "Giờ đóng cửa?", "23:00", true, new Document("rating", 5)),
                interaction("i-2", "Thời tiết?", "Không rõ", false, null)));
        when(repository.chunks(anyCollection())).thenReturn(Map.of("chunk-1", new Document("chunk_id", "chunk-1")
                .append("document_id", "doc-1")
                .append("document_version", 2)
                .append("filename", "noi-quy.pdf")
                .append("content", "Ký túc xá đóng cửa lúc 23:00.")
                .append("page_number", 4)));

        List<ChatAiHistoryMessageResponse> result = service.messages("conv-1");

        assertEquals("23:00", result.get(0).answer());
        assertEquals(5, result.get(0).feedbackRating());
        assertEquals("noi-quy.pdf", result.get(0).citations().get(0).filename());
        assertEquals(4, result.get(0).citations().get(0).pageNumber());
        // Không bám tài liệu và BQL không cho trả lời ngoài phạm vi → câu trả lời dự phòng như lúc hỏi.
        assertEquals("Liên hệ BQL", result.get(1).answer());
        assertNull(result.get(1).feedbackRating());
    }

    @Test
    void unknownConversationIsNotFound() {
        when(repository.messages("user-1", "other")).thenReturn(List.of());
        assertThrows(ApiException.class, () -> service.messages("other"));
        when(repository.delete("user-1", "other")).thenReturn(0L);
        assertThrows(ApiException.class, () -> service.delete("other"));
    }
}
