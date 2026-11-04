package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.*;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.chat.*;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.*;
import org.springframework.data.mongodb.core.*;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import static org.springframework.data.mongodb.core.query.Criteria.where;

/** Atomic Mongo updates plus bounded local locks for the single-instance simple broker deployment. */
@Service
@RequiredArgsConstructor
public class ChatConversationService {
    private final MongoTemplate mongo;
    private final ChatConversationRepository conversations;
    private final ChatAccessPolicy access;
    private final ChatParticipantResolver participants;
    private final ChatRealtimePublisher realtime;
    private final AuditLogService audit;
    private final ChatResponseMapper responses;
    private final Object[] locks=java.util.stream.IntStream.range(0,256).mapToObj(i -> new Object()).toArray();

    public <T> T locked(String id,Supplier<T> action) {
        synchronized(locks[Math.floorMod(id.hashCode(),locks.length)]) { return action.get(); }
    }
    public ChatConversation require(String id) {
        if(id==null || id.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST,"Thiếu mã cuộc trò chuyện");
        return conversations.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,"Không tìm thấy cuộc trò chuyện"));
    }
    public ChatConversation mineDocument() {
        User user=access.student();
        ChatConversation c=conversations.findByStudentId(user.getId()).orElseGet(() -> {
            ChatConversation initial=new ChatConversation(); initial.setStudentId(user.getId());
            participants.refreshStudent(initial);
            Instant now=Instant.now();
            Update update=new Update().setOnInsert("studentId",user.getId()).setOnInsert("studentCode",initial.getStudentCode())
                    .setOnInsert("studentName",initial.getStudentName()).setOnInsert("buildingId",initial.getBuildingId())
                    .setOnInsert("buildingName",initial.getBuildingName()).setOnInsert("roomCode",initial.getRoomCode())
                    .setOnInsert("status",ChatConversationStatus.OPEN).setOnInsert("lastMessagePreview","")
                    .setOnInsert("unreadByStudent",0).setOnInsert("unreadByStaff",0).setOnInsert("createdAt",now).setOnInsert("updatedAt",now);
            try { return mongo.findAndModify(Query.query(where("studentId").is(user.getId())),update,
                    FindAndModifyOptions.options().upsert(true).returnNew(true),ChatConversation.class); }
            catch(DuplicateKeyException e) { return conversations.findByStudentId(user.getId()).orElseThrow(() -> e); }
        });
        return c;
    }
    public ConversationResponse mine() {
        ChatConversation c=mineDocument();
        return locked(c.getId(),() -> { refreshLocation(c.getId()); return responses.conversation(require(c.getId())); });
    }
    public void refreshLocation(String id) {
        ChatConversation c=require(id); participants.refreshStudent(c);
        update(id,new Update().set("studentName",c.getStudentName()).set("studentCode",c.getStudentCode())
                .set("buildingId",c.getBuildingId()).set("buildingName",c.getBuildingName()).set("roomCode",c.getRoomCode()));
    }
    public ChatConversation update(String id,Update update) {
        return mongo.findAndModify(Query.query(where("_id").is(id)),update.set("updatedAt",Instant.now()),
                FindAndModifyOptions.options().returnNew(true),ChatConversation.class);
    }
    /** Clear assignments that no longer have both view and reply permissions before inbox filtering. */
    public void reconcileAssignments() {
        var ids=mongo.findDistinct(Query.query(where("assignedEmployeeId").ne(null)),"assignedEmployeeId",ChatConversation.class,String.class);
        for(String id:ids) if(participants.eligibleAssignee(id).isEmpty()) {
            mongo.updateMulti(Query.query(where("assignedEmployeeId").is(id)),new Update().unset("assignedEmployeeId")
                    .unset("assignedEmployeeName").set("updatedAt",Instant.now()),ChatConversation.class);
        }
    }
    public PageResponse<ConversationResponse> search(ConversationSearch r) {
        User actor=access.view(); reconcileAssignments();
        int page=r==null || r.page()==null?0:r.page(), size=r==null || r.size()==null?30:r.size();
        if(page<0 || size<1 || size>100) throw new ApiException(HttpStatus.BAD_REQUEST,"Phân trang không hợp lệ");
        List<Criteria> filters=new ArrayList<>();
        if(r!=null) {
            if(r.keyword()!=null && !r.keyword().isBlank()) {
                String regex=Pattern.quote(r.keyword().trim());
                filters.add(new Criteria().orOperator(where("studentName").regex(regex,"i"),where("studentCode").regex(regex,"i"),where("roomCode").regex(regex,"i")));
            }
            if(r.noRoomOnly()) filters.add(where("roomCode").is(null));
            if(r.buildingId()!=null && !r.buildingId().isBlank()) filters.add(where("buildingId").is(r.buildingId()));
            if(r.myBuildingsOnly()) filters.add(where("buildingId").in(participants.myBuildingIds(actor)));
            if(r.status()!=null) filters.add(where("status").is(r.status().name()));
            if(r.unreadOnly()) filters.add(where("unreadByStaff").gt(0));
            if("MINE".equals(r.scope())) filters.add(where("assignedEmployeeId").is(actor.getId()));
            else if("UNASSIGNED".equals(r.scope())) filters.add(where("assignedEmployeeId").is(null));
            else if(r.scope()!=null && !"ALL".equals(r.scope())) throw new ApiException(HttpStatus.BAD_REQUEST,"Bộ lọc không hợp lệ");
        }
        Query q=new Query(); if(!filters.isEmpty()) q.addCriteria(new Criteria().andOperator(filters));
        long count=mongo.count(q,ChatConversation.class);
        // Computed priorities keep unanswered unassigned conversations ahead of recent handled ones.
        var pipeline=new ArrayList<org.bson.Document>();
        pipeline.add(new org.bson.Document("$match",q.getQueryObject()));
        pipeline.add(new org.bson.Document("$addFields",new org.bson.Document("_priority",new org.bson.Document("$cond",List.of(
                new org.bson.Document("$and",List.of(new org.bson.Document("$eq",List.of("$status","OPEN")),
                        new org.bson.Document("$eq",Arrays.asList(new org.bson.Document("$ifNull",Arrays.asList("$assignedEmployeeId",null)),null)),
                        new org.bson.Document("$ne",Arrays.asList(new org.bson.Document("$ifNull",Arrays.asList("$waitingSince",null)),null)))),0,1)))));
        pipeline.add(new org.bson.Document("$sort",new org.bson.Document("_priority",1).append("waitingSince",1).append("lastMessageAt",-1).append("_id",1)));
        pipeline.add(new org.bson.Document("$skip",(long)page*size)); pipeline.add(new org.bson.Document("$limit",size));
        var documents=mongo.getCollection("chat_conversations").aggregate(pipeline).into(new ArrayList<>()).stream()
                .map(doc -> mongo.getConverter().read(ChatConversation.class,doc)).toList();
        var items=responses.conversations(documents);
        return new PageResponse<>(items,page,size,count,(int)Math.ceil((double)count/size),page==0,(long)(page+1)*size>=count);
    }
    public UnreadResponse unread(boolean student) {
        if(student) { access.student(); return new UnreadResponse(mineDocument().getUnreadByStudent()); }
        access.view(); return new UnreadResponse(mongo.count(Query.query(where("unreadByStaff").gt(0)),ChatConversation.class));
    }
    public UnreadResponse read(String id,boolean student) {
        User actor=student?access.student():access.view();
        return locked(id,() -> {
            ChatConversation c=require(id); if(student) access.own(c,actor);
            String prefix=student?"student":"staff";
            c=update(id,new Update().set(student?"unreadByStudent":"unreadByStaff",0).set(prefix+"LastReadAt",Instant.now()));
            realtime.publish("CONVERSATION_READ",c,null); return new UnreadResponse(0);
        });
    }
    public ConversationResponse assign(AssignRequest r,boolean transfer) {
        User actor=access.reply();
        if(transfer && (r.employeeId()==null || r.employeeId().isBlank()))
            throw new ApiException(HttpStatus.BAD_REQUEST,"Cần chọn người nhận bàn giao");
        return locked(r.id(),() -> {
            ChatConversation before=require(r.id());
            String targetId=r.employeeId()==null || r.employeeId().isBlank()?actor.getId():r.employeeId();
            User target=participants.eligibleAssignee(targetId).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,"Người nhận không có quyền hỗ trợ"));
            if(!transfer && before.getAssignedEmployeeId()!=null && !before.getAssignedEmployeeId().equals(targetId))
                throw new ApiException(HttpStatus.CONFLICT,"Cuộc trò chuyện đã có người nhận. Hãy dùng chuyển người xử lý.");
            if(before.getStatus()==ChatConversationStatus.CLOSED) throw new ApiException(HttpStatus.CONFLICT,"Hãy mở lại cuộc trò chuyện trước");
            if(targetId.equals(before.getAssignedEmployeeId())) return responses.conversation(before);
            ChatConversation after=update(r.id(),new Update().set("assignedEmployeeId",targetId).set("assignedEmployeeName",target.getFullName()));
            if(transfer && r.note()!=null && !r.note().isBlank()) internalNote(after,actor,r.note().trim());
            system(after,"Nhân viên "+target.getFullName()+" đang hỗ trợ bạn",null);
            record(transfer?"TRANSFER":"ASSIGN",before,after,actor);
            realtime.publish("CONVERSATION_UPDATED",after,null); return responses.conversation(after);
        });
    }
    public ConversationResponse close(String id) {
        User actor=access.reply(); return locked(id,() -> {
            ChatConversation before=require(id);
            if(before.getStatus()==ChatConversationStatus.CLOSED) return responses.conversation(before);
            ChatConversation after=closeDocument(id,actor.getId(),ChatCloseReason.RESOLVED);
            system(after,"Cuộc trò chuyện đã được giải quyết. Bạn có thể đánh giá chất lượng hỗ trợ.",null);
            record("CLOSE",before,after,actor); realtime.publish("CONVERSATION_UPDATED",after,null); return responses.conversation(after);
        });
    }
    public ChatConversation closeDocument(String id,String actor,ChatCloseReason reason) {
        return update(id,new Update().set("status",ChatConversationStatus.CLOSED).set("closedAt",Instant.now())
                .set("closedById",actor).set("closeReason",reason).unset("waitingSince"));
    }
    public ConversationResponse reopen(String id) {
        User actor=access.reply(); return locked(id,() -> {
            ChatConversation before=require(id),after=openDocument(before);
            if(before.getStatus()==ChatConversationStatus.CLOSED) { system(after,"Cuộc trò chuyện đã được mở lại",null); record("REOPEN",before,after,actor); }
            realtime.publish("CONVERSATION_UPDATED",after,null); return responses.conversation(after);
        });
    }
    public ChatConversation openDocument(ChatConversation c) {
        if(c.getStatus()==ChatConversationStatus.OPEN) return c;
        return update(c.getId(),new Update().set("status",ChatConversationStatus.OPEN).unset("closedAt").unset("closedById").unset("closeReason")
                .unset("rating").unset("ratingComment").unset("firstResponseAt").unset("assignedEmployeeId").unset("assignedEmployeeName")
                .unset("lastStaffMessageAt").set("sessionStartedAt",Instant.now()));
    }
    public ConversationResponse rate(RatingRequest r) {
        User actor=access.student(); String id=mineDocument().getId();
        return locked(id,() -> {
            ChatConversation c=require(id); access.own(c,actor);
            if(c.getStatus()!=ChatConversationStatus.CLOSED || c.getRating()!=null) throw new ApiException(HttpStatus.CONFLICT,"Chỉ đánh giá một lần sau khi đóng");
            if(r.rating()<1 || r.rating()>5) throw new ApiException(HttpStatus.BAD_REQUEST,"Điểm đánh giá từ 1 đến 5");
            c=update(id,new Update().set("rating",r.rating()).set("ratingComment",r.comment()==null?null:r.comment().trim()));
            realtime.publish("CONVERSATION_UPDATED",c,null); return responses.conversation(c);
        });
    }
    public ChatMessage system(ChatConversation c,String content,String linkedRequestId) {
        ChatMessage m=new ChatMessage(); m.setId(new ObjectId().toHexString()); m.setConversationId(c.getId());
        m.setSenderId("SYSTEM"); m.setSenderName("Ban quản lý"); m.setSenderRole(ChatSenderRole.STAFF);
        m.setType(ChatMessageType.SYSTEM); m.setContent(content); m.setLinkedRequestId(linkedRequestId);
        m.setClientMessageId(UUID.randomUUID().toString()); m.setCreatedAt(Instant.now()); mongo.insert(m);
        realtime.publish("MESSAGE_CREATED",require(c.getId()),m); return m;
    }
    private void internalNote(ChatConversation c,User actor,String content) {
        ChatMessage m=new ChatMessage(); m.setId(new ObjectId().toHexString()); m.setConversationId(c.getId()); m.setSenderId(actor.getId());
        m.setSenderName(actor.getFullName()); m.setSenderRole(ChatSenderRole.STAFF); m.setType(ChatMessageType.NOTE); m.setContent(content);
        m.setClientMessageId(UUID.randomUUID().toString()); m.setCreatedAt(Instant.now()); mongo.insert(m); realtime.publish("MESSAGE_CREATED",c,m);
    }
    private void record(String action,ChatConversation before,ChatConversation after,User actor) {
        audit.recordSuccessAfterCommit("CHAT",action,"Cập nhật cuộc trò chuyện hỗ trợ","CHAT_CONVERSATION",after.getId(),after.getStudentCode(),
                Map.of("status",before.getStatus()),Map.of("status",after.getStatus(),"assignee",Objects.toString(after.getAssignedEmployeeId(),"")),actor,Map.of());
    }
}
