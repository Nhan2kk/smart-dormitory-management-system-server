package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiBootstrapResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiFeedbackRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageResponse;
import fit.se.smartdormitorymanagementsystemserver.service.ChatAiService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/chat-ai")
@PreAuthorize("isAuthenticated()")
public class ChatAiController {
    private final ChatAiService chatAiService;

    public ChatAiController(ChatAiService chatAiService) {
        this.chatAiService = chatAiService;
    }

    @GetMapping("/bootstrap")
    public ChatAiBootstrapResponse getChatBootstrap() {
        return chatAiService.getChatBootstrap();
    }

    @PostMapping("/messages")
    public ChatAiMessageResponse sendChatMessage(@Valid @RequestBody ChatAiMessageRequest request) {
        return chatAiService.sendMessage(request);
    }

    @PostMapping("/interactions/{interactionId}/feedback")
    public ResponseEntity<Void> submitChatMessageFeedback(
            @PathVariable String interactionId,
            @Valid @RequestBody ChatAiFeedbackRequest request) {
        chatAiService.submitMessageFeedback(interactionId, request);
        return ResponseEntity.noContent().build();
    }
}
