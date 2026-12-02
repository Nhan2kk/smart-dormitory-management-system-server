package fit.se.smartdormitorymanagementsystemserver.observability;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.bson.conversions.Bson;

/** Dedicated small Mongo pool: short monitoring timeouts never change the application's DB client. */
public class ObservabilityMongoStore implements AutoCloseable {
    public static final String EVENTS = "rate_limit_events";
    public static final String REDIS_LOGS = "redis_server_logs";
    private final MongoClient client;
    private final MongoDatabase database;
    private volatile boolean indexesReady;

    /** Kết nối MongoDB theo URI; URI phải có tên database. */
    public ObservabilityMongoStore(String uri) {
        var connection = new ConnectionString(uri);
        if (connection.getDatabase() == null || connection.getDatabase().isBlank()) {
            throw new IllegalArgumentException("Observability MongoDB URI must include the application database name");
        }
        var settings = MongoClientSettings.builder().applyConnectionString(connection)
                .applyToClusterSettings(builder -> builder.serverSelectionTimeout(1500, TimeUnit.MILLISECONDS))
                .applyToSocketSettings(builder -> builder.connectTimeout(500, TimeUnit.MILLISECONDS)
                        .readTimeout(2000, TimeUnit.MILLISECONDS))
                .applyToConnectionPoolSettings(builder -> builder.minSize(0).maxSize(3)
                        .maxWaitTime(1000, TimeUnit.MILLISECONDS)).build();
        client = MongoClients.create(settings);
        database = client.getDatabase(connection.getDatabase());
    }

    /** Tạo index thời gian/môi trường và TTL cho hai collection giám sát (chạy một lần). */
    public synchronized void ensureIndexes() {
        if (indexesReady) return;
        for (String name : List.of(EVENTS, REDIS_LOGS)) {
            var collection = database.getCollection(name);
            collection.createIndex(Indexes.ascending("expiresAt"),
                    new IndexOptions().name("observability_expiry").expireAfter(0L, TimeUnit.SECONDS));
            collection.createIndex(Indexes.compoundIndex(Indexes.ascending("environment"),
                    Indexes.descending("occurredAt", "_id")), new IndexOptions().name("environment_time"));
        }
        database.getCollection(EVENTS).createIndex(Indexes.compoundIndex(
                Indexes.ascending("environment", "apiKey", "eventType"), Indexes.descending("occurredAt")),
                new IndexOptions().name("api_event_time"));
        database.getCollection(REDIS_LOGS).createIndex(Indexes.compoundIndex(
                Indexes.ascending("environment", "level", "instance"), Indexes.descending("occurredAt")),
                new IndexOptions().name("redis_level_instance_time"));
        indexesReady = true;
    }

    /** Đã tạo index xong chưa. */
    public boolean indexesReady() { return indexesReady; }
    /** Kiểm tra kết nối MongoDB. */
    public void ping() { database.runCommand(new Document("ping", 1)); }

    /** Ghi gộp sự kiện: cùng khóa thì cộng dồn số lần và cập nhật lần gần nhất (upsert). */
    public void writeAggregates(List<Document> documents) {
        var writes = new ArrayList<WriteModel<Document>>();
        for (Document document : documents) {
            var onInsert = new Document(document);
            onInsert.remove("_id");
            onInsert.remove("count");
            onInsert.remove("lastOccurredAt");
            onInsert.remove("retryAfterSeconds");
            var update = new Document("$setOnInsert", onInsert)
                    .append("$inc", new Document("count", document.getLong("count")))
                    .append("$max", new Document("lastOccurredAt", document.getDate("lastOccurredAt"))
                            .append("retryAfterSeconds", document.getLong("retryAfterSeconds")));
            writes.add(new UpdateOneModel<>(Filters.eq("_id", document.getString("_id")), update,
                    new UpdateOptions().upsert(true)));
        }
        if (!writes.isEmpty()) database.getCollection(EVENTS).bulkWrite(writes, new BulkWriteOptions().ordered(false));
    }

    /** Tìm bản ghi trong collection giám sát theo bộ lọc, mới nhất trước, phân trang. */
    public List<Document> search(String collection, Bson filter, int page, int size) {
        return search(collection, filter, Sorts.descending("occurredAt", "_id"), page, size);
    }

    /** Tìm bản ghi theo bộ lọc với thứ tự cho trước, phân trang (giới hạn thời gian chờ). */
    public List<Document> search(String collection, Bson filter, Bson sort, int page, int size) {
        checkCollection(collection);
        return database.getCollection(collection).find(filter)
                .sort(sort).skip(page * size).limit(size)
                .maxTime(1500, TimeUnit.MILLISECONDS).into(new ArrayList<>());
    }

    /** Đếm bản ghi theo bộ lọc (giới hạn thời gian chờ). */
    public long count(String collection, Bson filter) {
        checkCollection(collection);
        return database.getCollection(collection).countDocuments(filter,
                new CountOptions().maxTime(1500, TimeUnit.MILLISECONDS));
    }

    /** Thời điểm bản ghi mới nhất của môi trường kể từ mốc cắt; null nếu không có. */
    public Instant latest(String collection, String environment, Instant cutoff) {
        var rows = search(collection, Filters.and(Filters.eq("environment", environment),
                Filters.gte("occurredAt", Date.from(cutoff))), 0, 1);
        return rows.isEmpty() ? null : rows.getFirst().getDate("occurredAt").toInstant();
    }

    /** Chỉ cho đọc hai collection giám sát đã biết. */
    private void checkCollection(String collection) {
        if (!EVENTS.equals(collection) && !REDIS_LOGS.equals(collection)) throw new IllegalArgumentException("Unknown log source");
    }

    /** Đóng kết nối MongoDB. */
    @Override
    public void close() {
        client.close();
    }
}
