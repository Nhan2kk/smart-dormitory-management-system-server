package fit.se.smartdormitorymanagementsystemserver.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageResponse;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiDataSourceSetting;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChatAiServiceTests {
    private final ChatAiConfigurationService configurations = mock(ChatAiConfigurationService.class);
    private final CurrentUserService users = mock(CurrentUserService.class);
    private final AiChatClient ai = mock(AiChatClient.class);
    private final ChatAiService service = new ChatAiService(configurations, users, ai);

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
    }
}
