package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.chat.*;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.RedisReadRateLimiter;
import fit.se.smartdormitorymanagementsystemserver.service.NotifyService;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import static org.springframework.data.mongodb.core.query.Criteria.where;

@Service
@RequiredArgsConstructor
public class ChatMessageService {
    private final MongoTemplate mongo;
    private final ChatMessageRepository messages;
    private final AttachmentRepository attachments;
    private final ChatConversationService conversations;
    private final ChatAccessPolicy access;
    private final ChatSettingsService settings;
    private final ChatWorkingHoursPolicy hours;
    private final ChatRealtimePublisher realtime;
    private final ChatParticipantResolver participants;
    private final ChatPresenceTracker presence;
    private final NotifyService notifies;
    private final RedisReadRateLimiter limiter;
    private final ChatResponseMapper responses;
    @Value("${app.chat.messages-per-minute:20}") private int messagesPerMinute=20;
    /** Same switch as the global read limiter, so local runs without Redis can still send. */
    @Value("${app.rate-limit.enabled:true}") private boolean rateLimitEnabled=true;
    private static final Set<String> MIME=Set.of("image/jpeg","image/png","image/webp","application/pdf","application/vnd.openxmlformats-officedocument.wordprocessingml.document");

    public MessagePage search(MessageSearch r,boolean student) {
        User actor=student?access.student():access.view();
        String id=student?conversations.mineDocument().getId():r.conversationId();
        ChatConversation c=conversations.require(id); if(student) access.own(c,actor);
        int size=r==null || r.size()==null?30:r.size();
        if(size<1 || size>100) throw bad("Kích thước trang không hợp lệ");
        Query q=Query.query(where("conversationId").is(id));
        // Security boundary: NOTE is excluded by the database query, before pagination or mapping.
        if(student) q.addCriteria(where("type").ne(ChatMessageType.NOTE));
        if(r!=null && r.before()!=null) {
            if(r.beforeId()!=null) q.addCriteria(new Criteria().orOperator(where("createdAt").lt(r.before()),
                    new Criteria().andOperator(where("createdAt").is(r.before()),where("_id").lt(r.beforeId()))));
            else q.addCriteria(where("createdAt").lt(r.before()));
        }
        var found=mongo.find(q.with(Sort.by(Sort.Direction.DESC,"createdAt","_id")).limit(size+1),ChatMessage.class);
        return new MessagePage(responses.messages(found.stream().limit(size).toList()),found.size()>size);
    }
    public MessageResponse send(SendRequest r,boolean student,boolean note) {
        User actor=student?access.student():access.reply();
        validateIdentity(r.clientMessageId());
        String id=student?conversations.mineDocument().getId():r.conversationId();
        if(id==null) throw bad("Thiếu mã cuộc trò chuyện");
        return conversations.locked(id,() -> {
            ChatConversation c=conversations.require(id); if(student) access.own(c,actor);
            var existing=messages.findByConversationIdAndClientMessageId(id,r.clientMessageId());
            if(existing.isPresent()) {
                ChatMessage m=existing.get();
                if(!actor.getId().equals(m.getSenderId()) || student && m.getType()==ChatMessageType.NOTE) ChatAccessPolicy.forbidden();
                return responses.message(m);
            }
            String content=r.content()==null?"":r.content().trim();
            if(content.length()>2000) throw bad("Tin nhắn tối đa 2000 ký tự");
            List<ChatAttachment> files=validatedAttachments(r.attachmentIds(),actor);
            if(content.isEmpty() && files.isEmpty()) throw bad("Tin nhắn không được để trống");
            if(note && (content.isEmpty() || !files.isEmpty())) throw bad("Ghi chú cần nội dung và không đính kèm tệp");
            if(!student && !note) {
                if(c.getStatus()==ChatConversationStatus.CLOSED) throw conflict("Hãy mở lại cuộc trò chuyện trước khi trả lời");
                if(c.getAssignedEmployeeId()!=null && !actor.getId().equals(c.getAssignedEmployeeId()) && !r.confirmOtherAssignee())
                    throw conflict(c.getAssignedEmployeeName()+" đang xử lý. Vui lòng xác nhận trước khi trả lời.");
            }
            if(rateLimitEnabled && limiter.acquire(actor.getId(),"POST","chat.send",messagesPerMinute,60)>0)
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,"Bạn gửi quá nhanh, vui lòng thử lại sau","CHAT_RATE_LIMIT",null);
            if(student) { conversations.refreshLocation(id); c=conversations.openDocument(conversations.require(id)); }
            else if(!note && c.getAssignedEmployeeId()==null) {
                conversations.assign(new AssignRequest(id,null,null),false); c=conversations.require(id);
            }
            Instant now=Instant.now();
            ChatMessage m=new ChatMessage(); m.setId(new ObjectId().toHexString()); m.setConversationId(id);
            m.setSenderId(actor.getId()); m.setSenderName(actor.getFullName()); m.setSenderRole(student?ChatSenderRole.STUDENT:ChatSenderRole.STAFF);
            m.setType(note?ChatMessageType.NOTE:files.isEmpty()?ChatMessageType.TEXT:files.stream().allMatch(f -> f.contentType().startsWith("image/"))?ChatMessageType.IMAGE:ChatMessageType.FILE);
            m.setContent(content); m.setAttachments(files); m.setClientMessageId(r.clientMessageId()); m.setCreatedAt(now);
            try { m=messages.insert(m); } catch(DuplicateKeyException e) {
                ChatMessage duplicate=messages.findByConversationIdAndClientMessageId(id,r.clientMessageId()).orElseThrow(() -> e);
                if(!duplicate.getSenderId().equals(actor.getId())) ChatAccessPolicy.forbidden();
                return responses.message(duplicate);
            }
            if(!note) {
                String preview=content.isBlank()?files.getFirst().fileName():content;
                Update update=new Update().set("lastMessagePreview",preview.substring(0,Math.min(120,preview.length())))
                        .set("lastMessageAt",now).set("lastSenderRole",m.getSenderRole())
                        .inc(student?"unreadByStaff":"unreadByStudent",1).set(student?"lastStudentMessageAt":"lastStaffMessageAt",now);
                if(student && c.getWaitingSince()==null) update.set("waitingSince",now);
                if(student && c.getLastMessageAt()==null) update.set("sessionStartedAt",now);
                if(!student) { update.unset("waitingSince"); if(c.getFirstResponseAt()==null) update.set("firstResponseAt",now); }
                c=conversations.update(id,update);
            }
            realtime.publish("MESSAGE_CREATED",c,m);
            if(student) sendOffHours(c,now);
            else if(!note) {
                try { participants.student(c.getStudentId()).filter(u -> !presence.online(u.getUsername()))
                        .ifPresent(u -> notifies.createChatNotify(id,u)); }
                catch(RuntimeException e) { org.slf4j.LoggerFactory.getLogger(ChatMessageService.class).warn("Cannot persist chat notification for conversation {}",id); }
            }
            return responses.message(m);
        });
    }
    private void sendOffHours(ChatConversation c,Instant now) {
        ChatSettings s=settings.load();
        if(hours.needsNotice(s,c.getOffHoursNoticeSentAt(),now)) {
            String next=DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy").withZone(ZoneId.of(s.getTimezone())).format(hours.nextOpen(s,now));
            String content=s.getOffHoursMessage().replace("{nextOpenAt}",next);
            if(!s.getOffHoursMessage().contains("{nextOpenAt}")) content+=" ("+next+")";
            c=conversations.update(c.getId(),new Update().set("offHoursNoticeSentAt",now));
            conversations.system(c,content,null);
        }
    }
    private List<ChatAttachment> validatedAttachments(List<String> ids,User actor) {
        if(ids==null || ids.isEmpty()) return List.of();
        if(ids.size()>5 || new HashSet<>(ids).size()!=ids.size()) throw bad("Tối đa 5 tệp khác nhau");
        return ids.stream().map(id -> {
            var a=attachments.findById(id).orElseThrow(() -> bad("Tệp không tồn tại"));
            if(!actor.getId().equals(a.uploadedById())) throw new ApiException(HttpStatus.FORBIDDEN,"Tệp không thuộc người gửi");
            String mime=a.getContentType();
            if(mime==null || !MIME.contains(mime) || a.getSizeBytes()<=0 || a.getSizeBytes()>(mime.startsWith("image/")?5L:10L)*1024*1024)
                throw bad("Ảnh tối đa 5MB; PDF/DOCX tối đa 10MB; chỉ hỗ trợ JPEG, PNG, WEBP, PDF, DOCX");
            return new ChatAttachment(a.getId(),a.getCloudinaryUrl(),a.getCloudinaryPublicId(),a.getOriginalName(),mime,a.getSizeBytes());
        }).toList();
    }
    private void validateIdentity(String id) {
        try { if(id==null || !UUID.fromString(id).toString().equalsIgnoreCase(id)) throw new IllegalArgumentException(); }
        catch(IllegalArgumentException e) { throw bad("clientMessageId phải là UUID"); }
    }
    private ApiException bad(String text) { return new ApiException(HttpStatus.BAD_REQUEST,text); }
    private ApiException conflict(String text) { return new ApiException(HttpStatus.CONFLICT,text); }
}
