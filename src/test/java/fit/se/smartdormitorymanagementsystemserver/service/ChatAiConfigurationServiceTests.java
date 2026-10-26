package fit.se.smartdormitorymanagementsystemserver.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiConfigurationRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiConfigurationRequest.DataSourceRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiConfigurationResponse;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiDataSourceSetting;
import fit.se.smartdormitorymanagementsystemserver.repository.ChatAiConfigurationRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ChatAiConfigurationServiceTests {
    private static final List<String> LEGACY_SOURCES =
            List.of("regulations", "rooms", "guides", "utilities", "faq", "services");

    private final ChatAiConfigurationRepository repository = mock(ChatAiConfigurationRepository.class);
    private final ChatAiConfigurationService service = new ChatAiConfigurationService(repository, mock(CurrentUserService.class));

    @Test
    void legacyClientCannotReEnableDataSourcesDisabledByAdmin() {
        stored(Map.of("personal_data", false, "management_data", false));

        ChatAiConfigurationResponse saved = service.saveConfiguration(request(
                LEGACY_SOURCES.stream().map(id -> new DataSourceRequest(id, true)).toList()));

        assertThat(enabled(saved)).containsEntry("personal_data", false).containsEntry("management_data", false);
    }

    @Test
    void currentClientCanChangeDataSources() {
        stored(Map.of("personal_data", false, "management_data", true));
        List<DataSourceRequest> sources = new ArrayList<>(
                LEGACY_SOURCES.stream().map(id -> new DataSourceRequest(id, true)).toList());
        sources.add(new DataSourceRequest("personal_data", true));
        sources.add(new DataSourceRequest("management_data", false));

        ChatAiConfigurationResponse saved = service.saveConfiguration(request(sources));

        assertThat(enabled(saved)).containsEntry("personal_data", true).containsEntry("management_data", false);
    }

    @Test
    void configurationSavedBeforeDataSourcesExistedGetsThemEnabledOnce() {
        stored(Map.of());

        ChatAiConfigurationResponse current = service.getCurrentConfiguration();

        assertThat(enabled(current)).containsEntry("personal_data", true).containsEntry("management_data", true);
    }

    private void stored(Map<String, Boolean> dataSources) {
        var configuration = new ChatAiConfiguration();
        configuration.setId("DEFAULT");
        configuration.setEnabled(true);
        configuration.setTone("friendly");
        configuration.setLanguage("vi");
        configuration.setWelcomeMessage("Xin chào");
        configuration.setFallbackMessage("Liên hệ BQL");
        List<ChatAiDataSourceSetting> sources = new ArrayList<>();
        LEGACY_SOURCES.forEach(id -> sources.add(source(id, true)));
        dataSources.forEach((id, enabled) -> sources.add(source(id, enabled)));
        configuration.setDataSources(sources);
        when(repository.findById("DEFAULT")).thenReturn(Optional.of(configuration));
        when(repository.save(any(ChatAiConfiguration.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static ChatAiDataSourceSetting source(String id, boolean enabled) {
        var source = new ChatAiDataSourceSetting();
        source.setId(id);
        source.setEnabled(enabled);
        return source;
    }

    private static ChatAiConfigurationRequest request(List<DataSourceRequest> sources) {
        return new ChatAiConfigurationRequest(
                true, true, false, sources, "Xin chào", "Liên hệ BQL", "friendly", "vi", List.of());
    }

    private static Map<String, Boolean> enabled(ChatAiConfigurationResponse response) {
        return response.dataSources().stream().collect(Collectors.toMap(
                ChatAiConfigurationResponse.DataSourceResponse::id,
                ChatAiConfigurationResponse.DataSourceResponse::enabled));
    }
}
