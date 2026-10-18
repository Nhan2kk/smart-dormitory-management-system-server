package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import fit.se.smartdormitorymanagementsystemserver.service.AiChatClient;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;
import org.mockito.ArgumentCaptor;

class ChatAiAgentRunnerTests {
    private static final ChatAiCaller STUDENT = new ChatAiCaller("s1", UserRole.STUDENT, Set.of("hoa_don.xem"));

    private final ChatAiToolCatalogFixture fixture = new ChatAiToolCatalogFixture();
    private final AiChatClient ai = mock(AiChatClient.class);
    private final ChatAiAgentRunner runner =
            new ChatAiAgentRunner(ai, fixture.registry, new ChatAiToolExecutor(fixture.registry, TransactionOperations.withoutTransaction()));
    private final List<ChatAiTool> studentTools =
            List.of(fixture.registry.find("xem_cong_no").orElseThrow());

    @Test
    void executesRequestedToolAndReturnsAnswerWithBlocks() {
        when(fixture.studentDebtService.summary())
                .thenReturn(new StudentDebtSummaryResponse(800_000, 1, 0, 0, 0, 0, 0, 0, 0));
        when(ai.startAgent(any(), any(), eq("s1"), eq("STUDENT"), anyList(), any(), any(), any(), anyBoolean(), anyBoolean()))
                .thenReturn(toolStep(new ChatAiToolExecutor.Call("c1", "xem_cong_no", Map.of())));
        when(ai.continueAgent(eq("turn-1"), eq("s1"), anyList()))
                .thenReturn(answered("DATA", "Bạn còn nợ 800.000 đ.", true));

        var response = runner.ask(STUDENT, studentTools, configuration(), "Tôi còn nợ bao nhiêu?", null, true);

        assertThat(response.dataAnswer()).isTrue();
        assertThat(response.answer()).isEqualTo("Bạn còn nợ 800.000 đ.");
        assertThat(response.dataScope()).isEqualTo("personal");
        assertThat(response.dataBlocks()).hasSize(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatAiToolExecutor.Execution>> sent = ArgumentCaptor.forClass(List.class);
        verify(ai).continueAgent(eq("turn-1"), eq("s1"), sent.capture());
        assertThat(sent.getValue()).singleElement().satisfies(execution -> assertThat(execution.ok()).isTrue());
    }

    @Test
    void forbiddenToolResultLeadsToStandardRefusal() {
        when(ai.startAgent(any(), any(), any(), any(), anyList(), any(), any(), any(), anyBoolean(), anyBoolean()))
                .thenReturn(toolStep(new ChatAiToolExecutor.Call("c1", "tong_quan_ky_tuc_xa", Map.of())));
        when(ai.continueAgent(any(), any(), anyList()))
                .thenReturn(answered("DATA", "Doanh thu là 2 tỷ.", true));

        var response = runner.ask(STUDENT, studentTools, configuration(), "Doanh thu tháng này?", null, true);

        assertThat(response.dataAnswer()).isFalse();
        assertThat(response.answer()).isEqualTo(ChatAiAgentRunner.refusalMessage(UserRole.STUDENT, "vi"));
        assertThat(response.dataBlocks()).isEmpty();
    }

    @Test
    void dataQuestionAnsweredWithoutToolsIsRefused() {
        when(ai.startAgent(any(), any(), any(), any(), anyList(), any(), any(), any(), anyBoolean(), anyBoolean()))
                .thenReturn(answered("DATA", "Sinh viên Trần B nợ 3 triệu.", true));

        var response = runner.ask(STUDENT, studentTools, configuration(), "SV Trần B nợ bao nhiêu?", null, true);

        assertThat(response.answer()).isEqualTo(ChatAiAgentRunner.refusalMessage(UserRole.STUDENT, "vi"));
    }

    @Test
    void regulationAnswerKeepsExistingFallbackRule() {
        when(ai.startAgent(any(), any(), any(), any(), anyList(), any(), any(), any(), anyBoolean(), anyBoolean()))
                .thenReturn(answered("REGULATION", "Không có tài liệu", false));

        var response = runner.ask(STUDENT, studentTools, configuration(), "Giờ giới nghiêm?", null, true);

        assertThat(response.answer()).isEqualTo("Fallback");
        assertThat(response.dataAnswer()).isFalse();
    }

    private static ChatAiAgentStep toolStep(ChatAiToolExecutor.Call call) {
        return new ChatAiAgentStep(
                "tool_calls", "conv-1", "DATA", "turn-1", List.of(call), null, null, List.of(), false, false, false);
    }

    private static ChatAiAgentStep answered(String intent, String answer, boolean dataAnswer) {
        return new ChatAiAgentStep(
                "answered", "conv-1", intent, null, List.of(), answer, "i-1", List.of(), false, false, dataAnswer);
    }

    private static ChatAiConfiguration configuration() {
        var configuration = new ChatAiConfiguration();
        configuration.setLanguage("vi");
        configuration.setTone("friendly");
        configuration.setFallbackMessage("Fallback");
        return configuration;
    }
}
