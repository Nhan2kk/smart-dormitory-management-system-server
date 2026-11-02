package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiConfigurationRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiConfigurationResponse;
import fit.se.smartdormitorymanagementsystemserver.service.ChatAiConfigurationService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API cấu hình trợ lý chat AI (nguồn dữ liệu, câu hỏi gợi ý, lời chào). */
@RestController
@RequestMapping("/management/chat-ai-configuration")
@PreAuthorize("hasRole('ADMIN')")
public class ChatAiConfigurationController {
    private final ChatAiConfigurationService configurationService;

    /** Tạo controller dùng service cấu hình chat AI. */
    public ChatAiConfigurationController(ChatAiConfigurationService configurationService) {
        this.configurationService = configurationService;
    }

    /** Cấu hình chat AI đang áp dụng. */
    @PostMapping
    public ChatAiConfigurationResponse getCurrentChatAiConfiguration() {
        return configurationService.getCurrentConfiguration();
    }

    /** Lưu cấu hình chat AI. */
    @PutMapping
    public ChatAiConfigurationResponse saveChatAiConfiguration(
            @Valid @RequestBody ChatAiConfigurationRequest request) {
        return configurationService.saveConfiguration(request);
    }

    /** Khôi phục cấu hình chat AI mặc định. */
    @PostMapping("/restore-defaults")
    public ChatAiConfigurationResponse restoreDefaultChatAiConfiguration() {
        return configurationService.restoreDefaultConfiguration();
    }
}
