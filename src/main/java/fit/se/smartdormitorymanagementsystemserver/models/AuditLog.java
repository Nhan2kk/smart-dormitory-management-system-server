package fit.se.smartdormitorymanagementsystemserver.models;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Data
@Document(collection = "audit_logs")
@CompoundIndexes({
    @CompoundIndex(name = "category_occurred_at_idx", def = "{'category': 1, 'occurredAt': -1}"),
    @CompoundIndex(name = "actor_occurred_at_idx", def = "{'actorId': 1, 'occurredAt': -1}")
})
/** Nhật ký thao tác (collection audit_logs). */
public class AuditLog {
    public static final int CURRENT_SCHEMA_VERSION = 1;

    @Id
    private String id;

    @Indexed
    private String requestId;

    @Indexed
    private String category;

    @Indexed
    private String action;

    private String description;

    @Indexed
    private String outcome;

    @Indexed
    private String actorId;

    private String actorUsername;

    private String actorName;

    private String actorRole;

    private String targetType;

    @Indexed
    private String targetId;

    private String targetName;

    /**
     * Dữ liệu trước/sau dạng JSON thuần. Khai báo kiểu Map (không phải Object) để MongoDB không dựng lại
     * lớp Java từ {@code _class} của nhật ký cũ: lớp đó có thể đã đổi cấu trúc và làm lỗi khi đọc.
     */
    private Map<String, Object> beforeData;

    private Map<String, Object> afterData;

    private String httpMethod;

    private String requestPath;

    private String ipAddress;

    private String userAgent;

    private Map<String, Object> metadata = new LinkedHashMap<>();

    @Indexed
    private Instant occurredAt;

    private int schemaVersion;

    /** Nhật ký mới: sinh id, ghi thời điểm và phiên bản cấu trúc hiện tại. */
    public AuditLog() {
        id = UUID.randomUUID().toString();
        occurredAt = Instant.now();
        schemaVersion = CURRENT_SCHEMA_VERSION;
    }
}
