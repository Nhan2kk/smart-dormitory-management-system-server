package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.*;
import fit.se.smartdormitorymanagementsystemserver.service.chat.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/student/chat")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('tin_nhan.su_dung')")
@RequiredArgsConstructor
public class StudentChatController {
    private final ChatConversationService conversations;
    private final ChatMessageService messages;
    private final ChatSettingsService settings;
    private final ChatTypingService typing;
    @PostMapping("/conversation") public ConversationResponse conversation() { return conversations.mine(); }
    @PostMapping("/messages/search") public MessagePage messages(@Valid @RequestBody(required=false) MessageSearch r) { return messages.search(r,true); }
    @PostMapping("/messages/send") public MessageResponse send(@Valid @RequestBody SendRequest r) { return messages.send(r,true,false); }
    @PostMapping("/read") public UnreadResponse read() { return conversations.read(conversations.mineDocument().getId(),true); }
    @PostMapping("/unread-count") public UnreadResponse unread() { return conversations.unread(true); }
    @PostMapping("/info") public InfoResponse info() { return settings.info(); }
    /** Sinh viên đang soạn tin (Ban quản lý thấy dấu ba chấm). */
    @PostMapping("/typing") public void typing() { typing.studentTyping(); }
    @PostMapping("/rate") public ConversationResponse rate(@Valid @RequestBody RatingRequest r) { return conversations.rate(r); }
}
