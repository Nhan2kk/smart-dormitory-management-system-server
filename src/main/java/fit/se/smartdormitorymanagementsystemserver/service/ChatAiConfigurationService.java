package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiConfigurationRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiConfigurationResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiDataSourceSetting;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiQuickQuestion;
import fit.se.smartdormitorymanagementsystemserver.repository.ChatAiConfigurationRepository;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatAiConfigurationService {
    private static final String CONFIGURATION_ID = "DEFAULT";
    private static final List<String> SUPPORTED_DATA_SOURCE_IDS =
            List.of("regulations", "rooms", "guides", "utilities", "faq", "services");

    private final ChatAiConfigurationRepository configurationRepository;

    public ChatAiConfigurationService(ChatAiConfigurationRepository configurationRepository) {
        this.configurationRepository = configurationRepository;
    }

    @Transactional
    public ChatAiConfigurationResponse getCurrentConfiguration() {
        return ChatAiConfigurationResponse.from(findOrCreateDefaultConfiguration());
    }

    @Transactional
    public ChatAiConfiguration getRuntimeConfiguration() {
        return findOrCreateDefaultConfiguration();
    }

    @Transactional
    public ChatAiConfigurationResponse saveConfiguration(ChatAiConfigurationRequest request) {
        validateConfigurationRequest(request);
        ChatAiConfiguration configuration = configurationRepository
                .findById(CONFIGURATION_ID)
                .orElseGet(ChatAiConfigurationService::createEmptyConfiguration);
        applyRequest(configuration, request);
        return ChatAiConfigurationResponse.from(configurationRepository.save(configuration));
    }

    @Transactional
    public ChatAiConfigurationResponse restoreDefaultConfiguration() {
        ChatAiConfiguration defaultConfiguration = createDefaultConfiguration();
        return ChatAiConfigurationResponse.from(configurationRepository.save(defaultConfiguration));
    }

    private ChatAiConfiguration findOrCreateDefaultConfiguration() {
        return configurationRepository.findById(CONFIGURATION_ID).orElseGet(() ->
                configurationRepository.save(createDefaultConfiguration()));
    }

    private void validateConfigurationRequest(ChatAiConfigurationRequest request) {
        Set<String> sourceIds = new HashSet<>();
        for (ChatAiConfigurationRequest.DataSourceRequest source : request.dataSources()) {
            if (!SUPPORTED_DATA_SOURCE_IDS.contains(source.id()) || !sourceIds.add(source.id())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Nguồn dữ liệu Chat AI không hợp lệ hoặc bị trùng");
            }
        }
        if (sourceIds.size() != SUPPORTED_DATA_SOURCE_IDS.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cấu hình phải chứa đầy đủ nguồn dữ liệu Chat AI");
        }

        Set<String> questionIds = new HashSet<>();
        for (ChatAiConfigurationRequest.QuickQuestionRequest question : request.quickQuestions()) {
            if (!questionIds.add(question.id())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Mã câu hỏi gợi ý không được trùng");
            }
        }
    }

    private void applyRequest(ChatAiConfiguration configuration, ChatAiConfigurationRequest request) {
        configuration.setEnabled(request.enabled());
        configuration.setRegulationsOnly(request.regulationsOnly());
        configuration.setAllowOutOfScope(request.allowOutOfScope());
        configuration.setDataSources(new ArrayList<>(request.dataSources().stream().map(source -> {
            ChatAiDataSourceSetting setting = new ChatAiDataSourceSetting();
            setting.setId(source.id());
            setting.setEnabled(source.enabled());
            return setting;
        }).toList()));
        configuration.setWelcomeMessage(request.welcomeMessage().trim());
        configuration.setFallbackMessage(request.fallbackMessage().trim());
        configuration.setTone(request.tone());
        configuration.setLanguage(request.language());
        configuration.setQuickQuestions(new ArrayList<>(request.quickQuestions().stream().map(question -> {
            ChatAiQuickQuestion quickQuestion = new ChatAiQuickQuestion();
            quickQuestion.setId(question.id());
            quickQuestion.setTextKey(question.textKey().trim());
            return quickQuestion;
        }).toList()));
    }

    private static ChatAiConfiguration createEmptyConfiguration() {
        ChatAiConfiguration configuration = new ChatAiConfiguration();
        configuration.setId(CONFIGURATION_ID);
        return configuration;
    }

    private static ChatAiConfiguration createDefaultConfiguration() {
        ChatAiConfiguration configuration = createEmptyConfiguration();
        configuration.setEnabled(true);
        configuration.setRegulationsOnly(true);
        configuration.setAllowOutOfScope(false);
        configuration.setDataSources(new ArrayList<>(SUPPORTED_DATA_SOURCE_IDS.stream().map(id -> {
            ChatAiDataSourceSetting source = new ChatAiDataSourceSetting();
            source.setId(id);
            source.setEnabled(Set.of("regulations", "rooms", "guides", "faq").contains(id));
            return source;
        }).toList()));
        configuration.setWelcomeMessage(
                "Xin chào! Tôi là trợ lý ảo của KTX. Bạn có thể hỏi tôi về các quy định, thủ tục, chi phí, điện nước, an ninh và vệ sinh.");
        configuration.setFallbackMessage(
                "Hiện tại tôi chưa có thông tin về nội dung này. Vui lòng liên hệ ban quản lý KTX để được hỗ trợ thêm.");
        configuration.setTone("friendly");
        configuration.setLanguage("vi");
        configuration.setQuickQuestions(new ArrayList<>(List.of(
                quickQuestion("q1", "chatAi.questions.registration"),
                quickQuestion("q2", "chatAi.questions.curfew"),
                quickQuestion("q3", "chatAi.questions.utilities"),
                quickQuestion("q4", "chatAi.questions.guests"),
                quickQuestion("q5", "chatAi.questions.maintenance"))));
        return configuration;
    }

    private static ChatAiQuickQuestion quickQuestion(String id, String textKey) {
        ChatAiQuickQuestion question = new ChatAiQuickQuestion();
        question.setId(id);
        question.setTextKey(textKey);
        return question;
    }
}
