package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.*;
import fit.se.smartdormitorymanagementsystemserver.dto.common.*;
import fit.se.smartdormitorymanagementsystemserver.service.chat.*;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/management/chat")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('tin_nhan.xem')")
@RequiredArgsConstructor
public class ManagementChatController {
    private final ChatConversationService conversations;
    private final ChatMessageService messages;
    private final ChatStudentContextService context;
    private final ChatMaintenanceService maintenance;
    private final ChatSettingsService settings;
    private final ChatQuickReplyService quickReplies;
    private final ChatStatsService statistics;
    private final ChatParticipantResolver participants;
    private final ChatAccessPolicy access;
    private final ChatTypingService typing;
    @PostMapping("/conversations/search") public PageResponse<ConversationResponse> search(@Valid @RequestBody(required=false) ConversationSearch r) { return conversations.search(r); }
    @PostMapping("/conversations/detail") public ConversationDetail detail(@Valid @RequestBody IdRequest r) { return context.detail(r.id()); }
    @PostMapping("/messages/search") public MessagePage messages(@Valid @RequestBody MessageSearch r) { return messages.search(r,false); }
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tin_nhan.tra_loi')")
    @PostMapping("/messages/send") public MessageResponse send(@Valid @RequestBody SendRequest r) { return messages.send(r,false,false); }
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tin_nhan.tra_loi')")
    @PostMapping("/notes/send") public MessageResponse note(@Valid @RequestBody SendRequest r) { return messages.send(r,false,true); }
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tin_nhan.tra_loi')")
    @PostMapping("/conversations/assign") public ConversationResponse assign(@Valid @RequestBody AssignRequest r) { return conversations.assign(r,false); }
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tin_nhan.tra_loi')")
    @PostMapping("/conversations/transfer") public ConversationResponse transfer(@Valid @RequestBody AssignRequest r) { return conversations.assign(r,true); }
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tin_nhan.tra_loi')")
    @PostMapping("/conversations/close") public ConversationResponse close(@Valid @RequestBody IdRequest r) { return conversations.close(r.id()); }
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tin_nhan.tra_loi')")
    @PostMapping("/conversations/reopen") public ConversationResponse reopen(@Valid @RequestBody IdRequest r) { return conversations.reopen(r.id()); }
    /** Nhân viên đang soạn trả lời (sinh viên thấy dấu ba chấm). */
    @PostMapping("/conversations/typing") public void typing(@Valid @RequestBody IdRequest r) { typing.staffTyping(r.id()); }
    @PostMapping("/conversations/read") public UnreadResponse read(@Valid @RequestBody IdRequest r) { return conversations.read(r.id(),false); }
    @PostMapping("/unread-count") public UnreadResponse unread() { return conversations.unread(false); }
    @PostMapping("/student-context") public StudentContext context(@RequestBody MessageSearch r) { return context.context(r.conversationId()); }
    @PostMapping("/employees/search") public List<EmployeeResponse> employees() { access.view(); return participants.staff().stream().filter(access::canReply).map(u -> new EmployeeResponse(u.getId(),u.getFullName())).toList(); }
    @PostMapping("/buildings/search") public List<BuildingResponse> buildings() { return participants.buildings(); }
    @PreAuthorize("hasRole('ADMIN') or (hasAuthority('tin_nhan.tra_loi') and hasAuthority('bao_tri.xu_ly'))")
    @PostMapping("/conversations/create-maintenance-request") public RequestCreated maintenance(@Valid @RequestBody MaintenanceRequest r) { return maintenance.create(r); }
    @PostMapping("/quick-replies/search") public List<QuickReplyResponse> replies(@RequestBody(required=false) QuickReplySearch r) { return quickReplies.search(r); }
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/quick-replies/save") public QuickReplyResponse saveReply(@Valid @RequestBody QuickReplyRequest r) { return quickReplies.save(r); }
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/quick-replies/delete") public void deleteReply(@Valid @RequestBody IdRequest r) { quickReplies.delete(r.id()); }
    @PostMapping("/settings/detail") public SettingsResponse settings() { return settings.detail(); }
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/settings/save") public SettingsResponse saveSettings(@Valid @RequestBody SettingsRequest r) { return settings.save(r); }
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tin_nhan.xem')")
    @PostMapping("/stats") public StatsResponse stats(@Valid @RequestBody StatsRequest r) { return statistics.stats(r); }
}
