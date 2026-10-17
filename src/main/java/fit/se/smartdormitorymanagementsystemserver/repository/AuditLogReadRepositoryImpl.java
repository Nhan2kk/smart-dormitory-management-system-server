package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.AuditLog;
import java.util.List;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

/**
 * Đọc document thô, làm sạch rồi mới chuyển sang {@link AuditLog}, để một nhật ký cũ hỏng cấu trúc
 * không làm cả danh sách trả 500.
 */
public class AuditLogReadRepositoryImpl implements AuditLogReadRepository {
    private static final int LATEST_LIMIT = 100;
    private static final String OCCURRED_AT = "occurredAt";

    private final MongoOperations mongo;
    private final AuditLogDocumentSanitizer sanitizer = new AuditLogDocumentSanitizer();

    public AuditLogReadRepositoryImpl(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public List<AuditLog> findTop100ByOrderByOccurredAtDesc() {
        return findLatest(new Query());
    }

    @Override
    public List<AuditLog> findTop100ByCategoryOrderByOccurredAtDesc(String category) {
        return findLatest(Query.query(Criteria.where("category").is(category)));
    }

    private List<AuditLog> findLatest(Query query) {
        query.with(Sort.by(Sort.Direction.DESC, OCCURRED_AT)).limit(LATEST_LIMIT);
        String collection = mongo.getCollectionName(AuditLog.class);
        return mongo.find(query, Document.class, collection).stream()
                .map(raw -> mongo.getConverter().read(AuditLog.class, sanitizer.sanitize(raw)))
                .toList();
    }
}
