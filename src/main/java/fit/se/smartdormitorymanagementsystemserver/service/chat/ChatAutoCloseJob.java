package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatConversation;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import java.time.*;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import static org.springframework.data.mongodb.core.query.Criteria.where;

@Component
@RequiredArgsConstructor
public class ChatAutoCloseJob {
    private final MongoTemplate mongo;
    private final ChatSettingsService settings;
    private final ChatConversationService conversations;
    private final ChatRealtimePublisher realtime;
    private final AuditLogService audit;
    @Scheduled(fixedDelayString="${app.chat.auto-close-check-ms:300000}")
    public void closeInactive() {
        Instant cutoff=Instant.now().minus(Duration.ofHours(settings.load().getAutoCloseHours()));
        var candidates=mongo.find(Query.query(where("status").is(ChatConversationStatus.OPEN).and("waitingSince").is(null)
                .and("lastStaffMessageAt").ne(null).lte(cutoff)).limit(500),ChatConversation.class);
        for(var candidate:candidates) conversations.locked(candidate.getId(),() -> {
            var current=conversations.require(candidate.getId());
            if(current.getStatus()!=ChatConversationStatus.OPEN || current.getWaitingSince()!=null || current.getLastStaffMessageAt()==null
                    || current.getLastStaffMessageAt().isAfter(cutoff)) return null;
            var closed=conversations.closeDocument(current.getId(),"SYSTEM",ChatCloseReason.AUTO_INACTIVE);
            conversations.system(closed,"Cuộc trò chuyện tự đóng do không có phản hồi thêm từ sinh viên.",null);
            audit.recordSystemSuccess("CHAT","AUTO_CLOSE","Tự đóng cuộc trò chuyện","CHAT_CONVERSATION",closed.getId(),closed.getStudentCode(),null,null,Map.of());
            realtime.publish("CONVERSATION_UPDATED",closed,null); return null;
        });
    }
}
