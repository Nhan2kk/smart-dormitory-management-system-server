package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.*;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatQuickReply;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import static org.springframework.data.mongodb.core.query.Criteria.where;

@Service
@RequiredArgsConstructor
public class ChatQuickReplyService {
    private final MongoTemplate mongo;
    private final ChatAccessPolicy access;
    public List<QuickReplyResponse> search(QuickReplySearch r) {
        var actor=access.view(); Query q=new Query();
        if(r==null || !r.includeInactive() || actor.getRole()!=fit.se.smartdormitorymanagementsystemserver.enums.UserRole.ADMIN) q.addCriteria(where("active").is(true));
        if(r!=null && r.keyword()!=null && !r.keyword().isBlank()) {
            String text=Pattern.quote(r.keyword().trim()); q.addCriteria(new Criteria().orOperator(where("title").regex(text,"i"),where("shortcut").regex(text,"i"),where("content").regex(text,"i")));
        }
        return mongo.find(q.with(Sort.by("sortOrder","title")).limit(500),ChatQuickReply.class).stream().map(QuickReplyResponse::from).toList();
    }
    public QuickReplyResponse save(QuickReplyRequest r) {
        var actor=access.admin(); ChatQuickReply reply=r.id()==null?new ChatQuickReply():mongo.findById(r.id(),ChatQuickReply.class);
        if(reply==null) throw new ApiException(HttpStatus.NOT_FOUND,"Không tìm thấy mẫu trả lời");
        reply.setTitle(r.title().trim()); reply.setShortcut(r.shortcut().trim()); reply.setContent(r.content().trim());
        if(reply.getCreatedById()==null) reply.setCreatedById(actor.getId());
        reply.setActive(r.active()); reply.setSortOrder(r.sortOrder()); reply.setUpdatedAt(Instant.now());
        return QuickReplyResponse.from(mongo.save(reply));
    }
    public void delete(String id) { access.admin(); mongo.remove(Query.query(where("_id").is(id)),ChatQuickReply.class); }
}
