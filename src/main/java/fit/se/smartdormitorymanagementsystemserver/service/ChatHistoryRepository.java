package fit.se.smartdormitorymanagementsystemserver.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

/**
 * Đọc lịch sử chat AI trực tiếp từ MongoDB dùng chung với AI service.
 * AI service là nơi ghi ({@code interactions}: mỗi lượt hỏi đáp; {@code document_chunks}: đoạn tài liệu trích dẫn);
 * server chỉ đọc theo {@code user_id} của người đang đăng nhập và xoá cuộc trò chuyện của chính họ.
 * Tên trường giữ đúng như AI service lưu (snake_case).
 */
@Component
public class ChatHistoryRepository {
    static final String INTERACTIONS = "interactions";
    static final String CHUNKS = "document_chunks";
    /** Giới hạn để một màn lịch sử không tải quá nhiều. */
    private static final int MAX_CONVERSATIONS = 100;
    private static final int MAX_MESSAGES = 300;

    private final MongoTemplate mongoTemplate;

    /** Tạo kho đọc lịch sử chat do AI service lưu trong MongoDB. */
    public ChatHistoryRepository(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    /**
     * Gom lượt hỏi đáp theo cuộc trò chuyện: câu hỏi đầu, thời điểm đầu/cuối và số lượt; mới cập nhật lên trước.
     * Dùng index {@code ix_interaction_user_conversation} do AI service tạo.
     */
    public List<Document> conversations(String userId) {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("user_id").is(userId)),
                Aggregation.sort(Sort.by(Sort.Direction.ASC, "created_at")),
                Aggregation.group("conversation_id")
                        .first("question").as("title")
                        .min("created_at").as("createdAt")
                        .max("created_at").as("updatedAt")
                        .count().as("messageCount"),
                Aggregation.sort(Sort.by(Sort.Direction.DESC, "updatedAt")),
                Aggregation.limit(MAX_CONVERSATIONS));
        return mongoTemplate.aggregate(aggregation, INTERACTIONS, Document.class).getMappedResults();
    }

    /** Các lượt hỏi đáp của một cuộc trò chuyện, cũ trước mới sau. */
    public List<Document> messages(String userId, String conversationId) {
        Query query = Query.query(Criteria.where("user_id").is(userId).and("conversation_id").is(conversationId))
                .with(Sort.by(Sort.Direction.ASC, "created_at"))
                .limit(MAX_MESSAGES);
        return mongoTemplate.find(query, Document.class, INTERACTIONS);
    }

    /** Đoạn tài liệu theo {@code chunk_id} để dựng lại trích dẫn (tên file, trang, mục, nội dung). */
    public Map<String, Document> chunks(Collection<String> chunkIds) {
        if (chunkIds.isEmpty()) {
            return Map.of();
        }
        Query query = Query.query(Criteria.where("chunk_id").in(chunkIds));
        query.fields().include("chunk_id", "document_id", "document_version", "filename", "content", "page_number", "section");
        return mongoTemplate.find(query, Document.class, CHUNKS).stream()
                .collect(Collectors.toMap(chunk -> chunk.getString("chunk_id"), Function.identity(), (first, second) -> first));
    }

    /** Xoá mọi lượt hỏi đáp của một cuộc trò chuyện thuộc người dùng; trả số lượt đã xoá. */
    public long delete(String userId, String conversationId) {
        Query query = Query.query(Criteria.where("user_id").is(userId).and("conversation_id").is(conversationId));
        return mongoTemplate.remove(query, INTERACTIONS).getDeletedCount();
    }
}
