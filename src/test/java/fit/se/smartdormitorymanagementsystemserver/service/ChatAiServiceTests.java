package fit.se.smartdormitorymanagementsystemserver.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageResponse;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiDataSourceSetting;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiAgentRunner;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCaller;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCallerResolver;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolRegistry;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolScope;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ChatAiServiceTests {
    private final ChatAiConfigurationService configurations = mock(ChatAiConfigurationService.class);
    private final CurrentUserService users = mock(CurrentUserService.class);
    private final AiChatClient ai = mock(AiChatClient.class);
    private final ChatAiCallerResolver callers = mock(ChatAiCallerResolver.class);
    private final ChatAiAgentRunner agentRunner = mock(ChatAiAgentRunner.class);
    private final ChatAiTool studentTool = mock(ChatAiTool.class);
    private final ChatAiService service = new ChatAiService(
            configurations, users, ai, new ChatAiToolRegistry(List.of(studentTool)), callers, agentRunner);

    @Test
    void returnsGeneralAnswerWhenOutOfScopeIsEnabled() {
        setupConfiguration(true);
        var general = new ChatAiMessageResponse(
                "interaction-1", "conversation-1", "Thông tin chung", List.of(), false, true);
        when(ai.askQuestion(any(), eq(null), any(), any(), any(), eq(true), eq(true)))
                .thenReturn(general);

        var response = service.sendMessage(new ChatAiMessageRequest("Thủ đô của Pháp?", null));

        assertThat(response.answer()).isEqualTo("Thông tin chung");
        assertThat(response.outOfScopeAnswer()).isTrue();
        verify(ai).askQuestion(eq("Thủ đô của Pháp?"), eq(null), eq("user-1"),
                eq("friendly"), eq("vi"), eq(true), eq(true));
    }

    @Test
    void keepsConfiguredFallbackForUnansweredDormitoryQuestion() {
        setupConfiguration(true);
        when(ai.askQuestion(any(), eq(null), any(), any(), any(), eq(true), eq(true)))
                .thenReturn(new ChatAiMessageResponse(
                        "interaction-1", "conversation-1", "Không có tài liệu", List.of(), false, false));

        var response = service.sendMessage(new ChatAiMessageRequest("KTX đóng cửa mấy giờ?", null));

        assertThat(response.answer()).isEqualTo("Fallback đã cấu hình");
        assertThat(response.outOfScopeAnswer()).isFalse();
    }

    @Test
    void routesToDataAgentWhenCallerHasDataTools() {
        setupConfiguration(false);
        when(callers.current()).thenReturn(new ChatAiCaller("user-1", UserRole.STUDENT, Set.of("hoa_don.xem")));
        var data = new ChatAiMessageResponse(
                "interaction-2", "conversation-1", "Bạn còn nợ 0 đ", List.of(), false, false, true, "personal", List.of());
        when(agentRunner.ask(any(), eq(List.of(studentTool)), any(), eq("Tôi còn nợ bao nhiêu?"), eq(null), eq(true)))
                .thenReturn(data);

        var response = service.sendMessage(new ChatAiMessageRequest("Tôi còn nợ bao nhiêu?", null));

        assertThat(response.dataAnswer()).isTrue();
        verify(ai, never()).askQuestion(any(), any(), any(), any(), any(), anyBoolean(), anyBoolean());
    }

    @Test
    void keepsRegulationFlowWhenCallerHasNoDataTools() {
        setupConfiguration(true);
        when(callers.current()).thenReturn(new ChatAiCaller("user-1", UserRole.EMPLOYEE, Set.of()));
        when(ai.askQuestion(any(), eq(null), any(), any(), any(), eq(true), eq(true)))
                .thenReturn(new ChatAiMessageResponse("i", "c", "Về trước 23 giờ", List.of(), true, false));

        service.sendMessage(new ChatAiMessageRequest("Giờ giới nghiêm?", null));

        verify(agentRunner, never()).ask(any(), any(), any(), any(), any(), anyBoolean());
    }

    private void setupConfiguration(boolean allowOutOfScope) {
        var configuration = new ChatAiConfiguration();
        configuration.setEnabled(true);
        configuration.setAllowOutOfScope(allowOutOfScope);
        configuration.setTone("friendly");
        configuration.setLanguage("vi");
        configuration.setFallbackMessage("Fallback đã cấu hình");
        var regulations = new ChatAiDataSourceSetting();
        regulations.setId("regulations");
        regulations.setEnabled(true);
        configuration.setDataSources(List.of(regulations));
        when(configurations.getRuntimeConfiguration()).thenReturn(configuration);
        var user = new User();
        user.setId("user-1");
        when(users.requireCurrentUser()).thenReturn(user);
        when(callers.current()).thenReturn(new ChatAiCaller("user-1", UserRole.ADMIN, Set.of()));
        when(studentTool.name()).thenReturn("xem_cong_no");
        when(studentTool.scope()).thenReturn(ChatAiToolScope.PERSONAL);
        when(studentTool.allowedRoles()).thenReturn(Set.of(UserRole.STUDENT));
        when(studentTool.requiredAuthorities()).thenReturn(Set.of("hoa_don.xem"));
    }
}
