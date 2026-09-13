package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiConfigurationRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiConfigurationResponse;
import fit.se.smartdormitorymanagementsystemserver.service.ChatAiConfigurationService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/chat-ai-configuration")
@PreAuthorize("hasRole('ADMIN')")
public class ChatAiConfigurationController {
    private final ChatAiConfigurationService configurationService;

    public ChatAiConfigurationController(ChatAiConfigurationService configurationService) {
        this.configurationService = configurationService;
    }

    @GetMapping
    public ChatAiConfigurationResponse getCurrentChatAiConfiguration() {
        return configurationService.getCurrentConfiguration();
    }

    @PutMapping
    public ChatAiConfigurationResponse saveChatAiConfiguration(
            @Valid @RequestBody ChatAiConfigurationRequest request) {
        return configurationService.saveConfiguration(request);
    }

    @PostMapping("/restore-defaults")
    public ChatAiConfigurationResponse restoreDefaultChatAiConfiguration() {
        return configurationService.restoreDefaultConfiguration();
    }
}
