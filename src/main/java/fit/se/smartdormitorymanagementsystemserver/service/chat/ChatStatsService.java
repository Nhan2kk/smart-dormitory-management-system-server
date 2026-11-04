package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.ChatConversationStatus;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatConversation;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import static org.springframework.data.mongodb.core.query.Criteria.where;

@Service
@RequiredArgsConstructor
public class ChatStatsService {
    private final MongoTemplate mongo;
    private final ChatAccessPolicy access;
    public StatsResponse stats(StatsRequest r) {
        access.stats();
        if(!r.to().isAfter(r.from()) || Duration.between(r.from(),r.to()).toDays()>366) throw new ApiException(HttpStatus.BAD_REQUEST,"Khoảng thống kê tối đa 366 ngày");
        var items=mongo.find(Query.query(where("createdAt").gte(r.from()).lt(r.to())),ChatConversation.class);
        var first=items.stream().filter(c -> c.getFirstResponseAt()!=null).mapToDouble(c -> minutes(start(c),c.getFirstResponseAt())).average();
        var resolved=items.stream().filter(c -> c.getClosedAt()!=null).mapToDouble(c -> minutes(start(c),c.getClosedAt())).average();
        var ratings=items.stream().filter(c -> c.getRating()!=null).mapToInt(ChatConversation::getRating).summaryStatistics();
        return new StatsResponse(items.size(),items.stream().filter(c -> c.getStatus()==ChatConversationStatus.CLOSED).count(),
                items.stream().filter(c -> c.getWaitingSince()!=null).count(),first.isPresent()?first.getAsDouble():null,
                resolved.isPresent()?resolved.getAsDouble():null,ratings.getCount()==0?null:ratings.getAverage(),ratings.getCount());
    }
    private Instant start(ChatConversation c) { return c.getSessionStartedAt()==null?c.getCreatedAt():c.getSessionStartedAt(); }
    private double minutes(Instant a,Instant b) { return Math.max(0,Duration.between(a,b).toSeconds()/60.0); }
}
