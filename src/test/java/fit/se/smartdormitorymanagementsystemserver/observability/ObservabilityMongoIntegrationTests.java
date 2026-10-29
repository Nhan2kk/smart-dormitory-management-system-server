package fit.se.smartdormitorymanagementsystemserver.observability;

import static org.junit.jupiter.api.Assertions.*;

import com.mongodb.client.MongoClients;
import fit.se.smartdormitorymanagementsystemserver.dto.observability.ObservabilityDtos.Search;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimitProperties;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.*;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import static org.mockito.Mockito.mock;

/** Explicit loopback port and unique test DB only; never reads application.properties or .env. */
@EnabledIfSystemProperty(named = "observability.test.mongo.port", matches = "\\d+")
class ObservabilityMongoIntegrationTests {
    private String uri(String db) { return "mongodb://127.0.0.1:" + Integer.parseInt(System.getProperty("observability.test.mongo.port")) + "/" + db; }

    @Test
    void eventAggregationIndexesRetentionAndQueriesWorkWithRealMongoDb() {
        String db = "sdms_observability_test_" + UUID.randomUUID().toString().replace("-", "");
        var properties = new ObservabilityProperties();
        properties.setEnvironment("integration");
        try (var store = new ObservabilityMongoStore(uri(db)); var client = MongoClients.create(uri(db))) {
            store.ensureIndexes();
            var writer = new ObservabilityEventWriter(properties, Optional.of(store), new SimpleMeterRegistry());
            for (int i = 0; i < 3; i++) writer.blocked("user", "POST", "rooms", "/rooms/search", 2, "request-" + i);
            writer.flush();
            var service = new ObservabilityService(Optional.of(store), properties, new ReadRateLimitProperties(), writer, mock(StringRedisTemplate.class));
            var result = service.events(Search.defaults());
            assertEquals(3, result.content().stream().mapToLong(row -> row.count()).sum());
            var indexes = client.getDatabase(db).getCollection(ObservabilityMongoStore.REDIS_LOGS).listIndexes().into(new ArrayList<>());
            assertTrue(indexes.stream().anyMatch(index -> "observability_expiry".equals(index.getString("name")) && ((Number) index.get("expireAfterSeconds")).longValue() == 0));
            client.getDatabase(db).getCollection(ObservabilityMongoStore.REDIS_LOGS).insertMany(List.of(
                    new Document("occurredAt", Date.from(Instant.now())).append("environment", "integration").append("level", "WARN").append("message", "password=test-secret <script>sample</script>"),
                    new Document("occurredAt", Date.from(Instant.now())).append("environment", "another-env").append("level", "INFO").append("message", "hidden"),
                    new Document("occurredAt", Date.from(Instant.now().minusSeconds(8 * 86400L))).append("environment", "integration").append("message", "expired")));
            var logs = service.redisLogs(new Search(Instant.now().minusSeconds(30 * 86400L), null, 0, 20, null, null, null, null, null, null));
            assertEquals(1, logs.totalElements());
            assertFalse(logs.content().getFirst().message().contains("test-secret"));
            assertEquals("WARN", logs.content().getFirst().level());
            client.getDatabase(db).drop();
        }
    }

    @Test
    void realRedisContainerLogsArriveThroughFluentdWithBsonDatesAndNoCredentials() throws Exception {
        try (var client = MongoClients.create(uri("sdms_observability_test"))) {
            var collection = client.getDatabase("sdms_observability_test").getCollection(ObservabilityMongoStore.REDIS_LOGS);
            Document row = null;
            long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(30);
            while (row == null && System.nanoTime() < deadline) {
                row = collection.find(new Document("environment", "observability-test")).first();
                if (row == null) Thread.sleep(500);
            }
            assertNotNull(row, "Redis startup logs must reach MongoDB through the real collector");
            assertInstanceOf(Date.class, row.get("occurredAt"));
            assertInstanceOf(Date.class, row.get("expiresAt"));
            assertNotNull(row.getString("message"));
            assertNotNull(row.getString("level"));
            assertFalse(row.containsKey("container_id"), "Only whitelisted metadata is persisted");
        }
    }
}
