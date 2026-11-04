package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.ChatMessageType;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatMessage;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.SupportMaintenanceRequestService;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ChatMaintenanceService {
    private final ChatAccessPolicy access;
    private final ChatConversationService conversations;
    private final ChatMessageRepository messages;
    private final StudentRepository students;
    private final SupportMaintenanceRequestService maintenance;
    public RequestCreated create(MaintenanceRequest r) {
        var actor=access.reply();
        if(!access.has(actor,PermissionCodes.MAINTENANCE_PROCESS)) ChatAccessPolicy.forbidden();
        var c=conversations.require(r.id());
        List<String> attachmentIds=new ArrayList<>();
        if(r.attachmentMessageIds()!=null) for(String id:new LinkedHashSet<>(r.attachmentMessageIds())) {
            ChatMessage m=messages.findById(id).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,"Không tìm thấy tin đính kèm"));
            if(!m.getConversationId().equals(c.getId()) || m.getType()==ChatMessageType.NOTE) throw new ApiException(HttpStatus.BAD_REQUEST,"Tin nhắn không thuộc cuộc trò chuyện");
            m.getAttachments().forEach(a -> attachmentIds.add(a.id()));
        }
        var student=students.findById(c.getStudentId()).orElseThrow();
        var saved=maintenance.createFromChat(student,r.title().trim(),r.description().trim(),attachmentIds.stream().distinct().toList());
        // JPA transaction has committed before linking/publishing the Mongo system message.
        conversations.system(c,"Đã tạo yêu cầu bảo trì #"+saved.id(),saved.id());
        return new RequestCreated(saved.id());
    }
}
