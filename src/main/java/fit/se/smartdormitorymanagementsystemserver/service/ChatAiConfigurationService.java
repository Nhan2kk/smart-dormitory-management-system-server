package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiConfigurationRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiConfigurationResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiDataSourceSetting;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiQuickQuestion;
import fit.se.smartdormitorymanagementsystemserver.repository.ChatAiConfigurationRepository;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cấu hình trợ lý chat AI: bật/tắt, nguồn dữ liệu, giọng điệu, ngôn ngữ, câu hỏi gợi ý. */
@Service
public class ChatAiConfigurationService {
    private static final String CONFIGURATION_ID = "DEFAULT";
    private static final List<String> SUPPORTED_DATA_SOURCE_IDS =
            List.of("regulations", "rooms", "guides", "utilities", "faq", "services",
                    ChatAiDataSources.PERSONAL_DATA, ChatAiDataSources.MANAGEMENT_DATA,
                    ChatAiDataSources.FACILITY_DATA, ChatAiDataSources.STAFF_DATA, ChatAiDataSources.STRUCTURED_QUERY,
                    ChatAiDataSources.POLICY_DATA);
    /** Nguồn thêm sau: cấu hình đã lưu trước đó hoặc client cũ không gửi thì mặc định bật. */
    private static final Set<String> ENABLED_BY_DEFAULT_DATA_SOURCE_IDS = Set.of(
            "regulations", "rooms", "guides", "faq",
            ChatAiDataSources.PERSONAL_DATA, ChatAiDataSources.MANAGEMENT_DATA,
            ChatAiDataSources.FACILITY_DATA, ChatAiDataSources.STAFF_DATA, ChatAiDataSources.STRUCTURED_QUERY,
            ChatAiDataSources.POLICY_DATA);

    private static final List<String> LEGACY_DATA_SOURCE_IDS =
            List.of("regulations", "rooms", "guides", "utilities", "faq", "services");

    private final ChatAiConfigurationRepository configurationRepository;
    private final CurrentUserService currentUser;

    /** Tạo dịch vụ cấu hình chat AI. */
    public ChatAiConfigurationService(ChatAiConfigurationRepository configurationRepository, CurrentUserService currentUser) {
        this.configurationRepository = configurationRepository;
        this.currentUser = currentUser;
    }

    /** Cấu hình hiện tại (tạo mặc định nếu chưa có). */
    @Transactional
    public ChatAiConfigurationResponse getCurrentConfiguration() {
        return ChatAiConfigurationResponse.from(findOrCreateDefaultConfiguration());
    }

    /** Cấu hình dùng khi trả lời chat. */
    @Transactional
    public ChatAiConfiguration getRuntimeConfiguration() {
        return findOrCreateDefaultConfiguration();
    }

    /** Lưu cấu hình đã kiểm tra, ghi người cập nhật. */
    @Transactional
    public ChatAiConfigurationResponse saveConfiguration(ChatAiConfigurationRequest request) {
        validateConfigurationRequest(request);
        ChatAiConfiguration configuration = configurationRepository
                .findById(CONFIGURATION_ID)
                .orElseGet(ChatAiConfigurationService::createEmptyConfiguration);
        applyRequest(configuration, request);
        configuration.setUpdatedBy(currentUser.getCurrentUser());
        return ChatAiConfigurationResponse.from(configurationRepository.save(configuration));
    }

    /** Khôi phục cấu hình mặc định, ghi người cập nhật. */
    @Transactional
    public ChatAiConfigurationResponse restoreDefaultConfiguration() {
        ChatAiConfiguration defaultConfiguration = createDefaultConfiguration();
        defaultConfiguration.setUpdatedBy(currentUser.getCurrentUser());
        return ChatAiConfigurationResponse.from(configurationRepository.save(defaultConfiguration));
    }

    /** Cấu hình hiện có (bổ sung nguồn dữ liệu mới) hoặc tạo mặc định. */
    private ChatAiConfiguration findOrCreateDefaultConfiguration() {
        return configurationRepository.findById(CONFIGURATION_ID)
                .map(configuration -> appendMissingDataSources(configuration)
                        ? configurationRepository.save(configuration)
                        : configuration)
                .orElseGet(() -> configurationRepository.save(createDefaultConfiguration()));
    }

    /** Bổ sung nguồn dữ liệu mới cho cấu hình đã lưu trước khi có nguồn đó. */
    private static boolean appendMissingDataSources(ChatAiConfiguration configuration) {
        Set<String> present = new HashSet<>();
        configuration.getDataSources().forEach(source -> present.add(source.getId()));
        boolean changed = false;
        for (String id : SUPPORTED_DATA_SOURCE_IDS) {
            if (present.contains(id)) continue;
            configuration.getDataSources().add(dataSource(id));
            changed = true;
        }
        return changed;
    }

    /** Nguồn dữ liệu bật sẵn. */
    private static ChatAiDataSourceSetting dataSource(String id) {
        ChatAiDataSourceSetting source = new ChatAiDataSourceSetting();
        source.setId(id);
        source.setEnabled(ENABLED_BY_DEFAULT_DATA_SOURCE_IDS.contains(id));
        return source;
    }

    /** Nguồn dữ liệu phải được hỗ trợ và không trùng; câu hỏi gợi ý không trùng. */
    private void validateConfigurationRequest(ChatAiConfigurationRequest request) {
        Set<String> sourceIds = new HashSet<>();
        for (ChatAiConfigurationRequest.DataSourceRequest source : request.dataSources()) {
            if (!SUPPORTED_DATA_SOURCE_IDS.contains(source.id()) || !sourceIds.add(source.id())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Nguồn dữ liệu Chat AI không hợp lệ hoặc bị trùng");
            }
        }
        if (!sourceIds.containsAll(LEGACY_DATA_SOURCE_IDS)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cấu hình phải chứa đầy đủ nguồn dữ liệu Chat AI");
        }

        Set<String> questionIds = new HashSet<>();
        for (ChatAiConfigurationRequest.QuickQuestionRequest question : request.quickQuestions()) {
            if (!questionIds.add(question.id())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Mã câu hỏi gợi ý không được trùng");
            }
        }
    }

    /** Gán dữ liệu gửi lên vào cấu hình. */
    private void applyRequest(ChatAiConfiguration configuration, ChatAiConfigurationRequest request) {
        configuration.setEnabled(request.enabled());
        configuration.setRegulationsOnly(request.regulationsOnly());
        configuration.setAllowOutOfScope(request.allowOutOfScope());
        // Client cũ không biết nguồn mới: nguồn thiếu trong request giữ đúng giá trị admin đã lưu.
        // Mặc định chỉ áp dụng khi cấu hình chưa từng có nguồn đó (tạo mới hoặc lần nâng cấp đầu).
        Map<String, Boolean> saved = new HashMap<>();
        configuration.getDataSources().forEach(source -> saved.put(source.getId(), source.isEnabled()));
        Map<String, Boolean> requested = new HashMap<>();
        request.dataSources().forEach(source -> requested.put(source.id(), source.enabled()));
        configuration.setDataSources(new ArrayList<>(SUPPORTED_DATA_SOURCE_IDS.stream().map(id -> {
            ChatAiDataSourceSetting setting = dataSource(id);
            Boolean enabled = requested.containsKey(id) ? requested.get(id) : saved.get(id);
            if (enabled != null) setting.setEnabled(enabled);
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

    /** Cấu hình rỗng với id mặc định. */
    private static ChatAiConfiguration createEmptyConfiguration() {
        ChatAiConfiguration configuration = new ChatAiConfiguration();
        configuration.setId(CONFIGURATION_ID);
        return configuration;
    }

    /** Cấu hình mặc định: bật, mọi nguồn dữ liệu, câu hỏi gợi ý sẵn. */
    private static ChatAiConfiguration createDefaultConfiguration() {
        ChatAiConfiguration configuration = createEmptyConfiguration();
        configuration.setEnabled(true);
        configuration.setRegulationsOnly(true);
        configuration.setAllowOutOfScope(false);
        configuration.setDataSources(new ArrayList<>(SUPPORTED_DATA_SOURCE_IDS.stream()
                .map(ChatAiConfigurationService::dataSource)
                .toList()));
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

    /** Câu hỏi gợi ý theo khóa i18n. */
    private static ChatAiQuickQuestion quickQuestion(String id, String textKey) {
        ChatAiQuickQuestion question = new ChatAiQuickQuestion();
        question.setId(id);
        question.setTextKey(textKey);
        return question;
    }
}
