package fit.se.smartdormitorymanagementsystemserver.ratelimit;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.classreading.CachingMetadataReaderFactory;
import org.springframework.web.bind.annotation.RequestMapping;

/** No application context or production DB: check all controller metadata against the reviewed list. */
class ReadRateLimitInventoryTests {
    @Test
    void annotationsMatchEveryDocumentedRouteAndDoNotCoverCollectionReturningWrites() throws Exception {
        var actual = new TreeSet<String>();
        var keys = new HashMap<String, String>();
        var collectionWrites = Set.of("AttachmentController#uploadBatch", "RegulationController#uploadBatch",
                "RoomUtilityManagementController#initializeMany");
        // Operational history must remain readable when Redis is down; its admin-only queries are bounded separately.
        var diagnosticReads = Set.of("ObservabilityController#events", "ObservabilityController#redisLogs");
        var metadata = new CachingMetadataReaderFactory();
        for (var resource : new PathMatchingResourcePatternResolver().getResources(
                "classpath*:fit/se/smartdormitorymanagementsystemserver/controller/*.class")) {
            Class<?> type = Class.forName(metadata.getMetadataReader(resource).getClassMetadata().getClassName());
            RequestMapping base = AnnotatedElementUtils.findMergedAnnotation(type, RequestMapping.class);
            if (base == null) continue;
            for (var method : type.getDeclaredMethods()) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
                if (mapping == null) continue;
                String handler = type.getSimpleName() + "#" + method.getName();
                ReadRateLimit policy = method.getAnnotation(ReadRateLimit.class);
                String returnType = method.getGenericReturnType().getTypeName();
                boolean collection = returnType.contains("java.util.List<") || returnType.contains(".PageResponse<");
                if (collectionWrites.contains(handler) || diagnosticReads.contains(handler)) {
                    assertNull(policy, "A write returning a list must remain outside the limiter: " + handler);
                } else if (collection) {
                    assertNotNull(policy, "Review the new collection endpoint and add it to the inventory: " + handler);
                }
                if (policy == null) continue;
                assertEquals(5, policy.maxRequests(), handler);
                assertEquals(2, policy.windowSeconds(), handler);
                assertTrue(policy.key().matches("[a-zA-Z0-9._-]{1,120}"), handler);
                assertNull(keys.putIfAbsent(policy.key(), handler), "Duplicate logical API key: " + policy.key());
                String[] bases = base.path().length == 0 ? new String[]{""} : base.path();
                String[] paths = mapping.path().length == 0 ? new String[]{""} : mapping.path();
                for (var verb : mapping.method()) for (String prefix : bases) for (String path : paths) {
                    actual.add(verb + "\t" + prefix + path + "\t" + policy.key() + "\t" + handler);
                }
            }
        }
        var expected = new TreeSet<>(Files.readAllLines(Path.of("src/test/resources/read-rate-limited-apis.tsv"))
                .stream().skip(1).toList());
        assertEquals(expected, actual);
        assertTrue(actual.stream().anyMatch(line -> line.contains("/management/utilities/rooms\t")));
        assertTrue(actual.stream().anyMatch(line -> line.contains("/management/ai/anomaly-models/jobs\t")));
        assertTrue(actual.stream().noneMatch(line -> line.startsWith("POST\t/internal/")));
    }
}
