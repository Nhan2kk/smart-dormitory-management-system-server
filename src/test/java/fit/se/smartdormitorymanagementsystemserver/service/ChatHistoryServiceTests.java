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
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCaller;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCallerResolver;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolRegistry;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolScope;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChatHistoryServiceTests {
    private final ChatHistoryRepository repository = mock(ChatHistoryRepository.class);
    private final CurrentUserService currentUserService = mock(CurrentUserService.class);
    private final ChatAiConfigurationService configurationService = mock(ChatAiConfigurationService.class);
    private final ChatAiConfiguration configuration = new ChatAiConfiguration();
    private final ChatAiTool debtTool = mock(ChatAiTool.class);
    private final ChatAiCallerResolver callerResolver = mock(ChatAiCallerResolver.class);
    private final ChatHistoryService service = new ChatHistoryService(
            repository, currentUserService, configurationService, new ChatAiToolRegistry(List.of(debtTool)),
            callerResolver);

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId("user-1");
        when(currentUserService.requireCurrentUser()).thenReturn(user);
        configuration.setFallbackMessage("Liên hệ BQL");
        configuration.setAllowOutOfScope(false);
        when(configurationService.getRuntimeConfiguration()).thenReturn(configuration);
        when(debtTool.name()).thenReturn("xem_cong_no");
        when(debtTool.scope()).thenReturn(ChatAiToolScope.PERSONAL);
        when(debtTool.allowedRoles()).thenReturn(Set.of(UserRole.STUDENT));
        when(debtTool.requiredAuthorities()).thenReturn(Set.of("hoa_don.xem"));
        when(callerResolver.current()).thenReturn(new ChatAiCaller("user-1", UserRole.STUDENT, Set.of("hoa_don.xem")));
    }

    private static Document dataInteraction(String answer) {
        return new Document("interaction_id", "i-data")
                .append("conversation_id", "conv-1")
                .append("user_id", "user-1")
                .append("question", "Tôi nợ bao nhiêu?")
                .append("answer", answer)
                .append("grounded", false)
                .append("intent", "DATA")
                .append("tools_used", List.of("xem_cong_no"))
                .append("created_at", Date.from(Instant.parse("2026-10-09T03:00:00Z")));
    }

    @Test
    void dataAnswerIsShownWhileToolIsStillAllowed() {
        when(repository.messages("user-1", "conv-1")).thenReturn(List.of(dataInteraction("Bạn nợ 1.200.000 đ")));
        when(repository.chunks(anyCollection())).thenReturn(Map.of());

        assertEquals("Bạn nợ 1.200.000 đ", service.messages("conv-1").getFirst().answer());
    }

    @Test
    void dataAnswerIsHiddenAfterPermissionIsRevoked() {
        when(callerResolver.current()).thenReturn(new ChatAiCaller("user-1", UserRole.STUDENT, Set.of()));
        when(repository.messages("user-1", "conv-1")).thenReturn(List.of(dataInteraction("Bạn nợ 1.200.000 đ")));
        when(repository.chunks(anyCollection())).thenReturn(Map.of());

        assertEquals(ChatHistoryService.HIDDEN_DATA_ANSWER_VI, service.messages("conv-1").getFirst().answer());
    }

    @Test
    void groupedToolAnswerIsHiddenAfterPartialPermissionRevocation() {
        when(debtTool.name()).thenReturn("yeu_cau_dang_cho");
        when(debtTool.requiredAuthorities()).thenReturn(Set.of("tra_phong.xem", "bao_tri.xem"));
        when(callerResolver.current()).thenReturn(new ChatAiCaller(
                "user-1", UserRole.STUDENT, Set.of("bao_tri.xem")));
        Document row = dataInteraction("Private checkout data")
                .append("tools_used", List.of("yeu_cau_dang_cho"))
                .append("tool_authorities", new Document("yeu_cau_dang_cho", List.of("tra_phong.xem")));
        when(repository.messages("user-1", "conv-1")).thenReturn(List.of(row));
        when(repository.chunks(anyCollection())).thenReturn(Map.of());
        assertEquals(ChatHistoryService.HIDDEN_DATA_ANSWER_VI, service.messages("conv-1").getFirst().answer());
        row.remove("tool_authorities");
        assertEquals(ChatHistoryService.HIDDEN_DATA_ANSWER_VI, service.messages("conv-1").getFirst().answer());
        row.append("tool_authorities", new Document("yeu_cau_dang_cho", List.of("bao_tri.xem")));
        assertEquals("Private checkout data", service.messages("conv-1").getFirst().answer());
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
