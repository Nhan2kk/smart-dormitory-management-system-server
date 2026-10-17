package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.*;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos;
import fit.se.smartdormitorymanagementsystemserver.models.AuditLog;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import fit.se.smartdormitorymanagementsystemserver.repository.AuditLogDocumentSanitizer;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Nhật ký hệ thống phải đọc được dù lớp Java đã lưu trong nhật ký cũ đổi cấu trúc. Không kết nối
 * MongoDB thật: chỉ dùng bộ chuyển đổi của Spring Data trên Document trong bộ nhớ.
 */
class AuditLogReadCompatibilityTests {
  private final MappingMongoConverter converter;
  private final AuditDataNormalizer normalizer;

  AuditLogReadCompatibilityTests() {
    // Cấu hình giống Spring Boot: Instant, Date... là kiểu cơ bản của Mongo.
    var conversions = new MongoCustomConversions(List.of());
    var context = new MongoMappingContext();
    context.setSimpleTypeHolder(conversions.getSimpleTypeHolder());
    context.afterPropertiesSet();
    converter = new MappingMongoConverter(NoOpDbRefResolver.INSTANCE, context);
    converter.setCustomConversions(conversions);
    converter.afterPropertiesSet();
    ObjectMapper mapper = JsonMapper.builder().build();
    normalizer = new AuditDataNormalizer(mapper);
  }

  @Test
  void oldLogWithClassOfChangedRecordStillReads() {
    // Nhật ký "lưu cấu hình lịch chốt" của bản cũ: Mongo lưu kèm _class của record Schedule với các
    // trường cũ. Record Schedule hiện tại có trường số nguyên mới (dueMinute, minPaymentDays...).
    var oldSchedule =
        new Document("_class", RoomUtilityDtos.Schedule.class.getName())
            .append("id", "s1")
            .append("closeDay", 25)
            .append("paymentDays", 10)
            .append("warningHours", 72)
            .append("level2OverdueDays", 2);
    var doc =
        new Document("_id", "log-1")
            .append("category", "Điện nước")
            .append("action", "CONFIGURE_BILLING_SCHEDULE")
            .append("afterData", oldSchedule);
    var log = converter.read(AuditLog.class, doc);
    assertEquals("CONFIGURE_BILLING_SCHEDULE", log.getAction());
    assertEquals(72, log.getAfterData().get("warningHours"));
    assertEquals(25, log.getAfterData().get("closeDay"));
  }

  @Test
  void newLogsAreStoredAsPlainJsonWithoutJavaClass() {
    var schedule =
        new RoomUtilityDtos.Schedule(
            "s1", 1, 0, 10, 23, 59, 9, 3, 72, 8, 5, 48, true, 30, 3, 12, true,
            Instant.parse("2026-11-01T00:00:00Z"), null);
    Map<String, Object> plain = normalizer.toMap(schedule);
    assertEquals(10, plain.get("dueDayOfMonth"));
    assertTrue(plain.get("effectiveFrom") instanceof String);
    var log = new AuditLog();
    log.setId("log-2");
    log.setAfterData(plain);
    var written = new Document();
    converter.write(log, written);
    var afterData = (Document) written.get("afterData");
    assertNull(afterData.get("_class"));
    assertEquals(10, converter.read(AuditLog.class, written).getAfterData().get("dueDayOfMonth"));
  }

  @Test
  void nonObjectValuesAreWrapped() {
    assertEquals(List.of("a", "b"), normalizer.toMap(List.of("a", "b")).get("value"));
    assertEquals("text", normalizer.toMap("text").get("value"));
    assertNull(normalizer.toMap(null));
  }

  /** Mô hình nhật ký như bản trước khi sửa: afterData khai báo kiểu Object. */
  static class LegacyAuditLog {
    String id;
    Object afterData;
  }

  @Test
  void rootCauseObjectFieldRebuildsChangedRecordAndFails() {
    // Tái hiện lỗi 500 của /audit-logs/search: kiểu Object khiến Mongo dựng lại record Schedule mới
    // từ dữ liệu cũ thiếu trường số nguyên.
    var doc =
        new Document("_id", "log-1")
            .append(
                "afterData",
                new Document("_class", RoomUtilityDtos.Schedule.class.getName())
                    .append("id", "s1")
                    .append("warningHours", 72));
    assertThrows(RuntimeException.class, () -> converter.read(LegacyAuditLog.class, doc));
  }

  private final AuditLogDocumentSanitizer sanitizer = new AuditLogDocumentSanitizer();

  @Test
  void nestedClassOfChangedRecordIsStrippedBeforeReading() {
    // Nhật ký cũ có danh sách/object con kèm _class của record đã đổi cấu trúc.
    var nested =
        new Document("_class", RoomUtilityDtos.Schedule.class.getName())
            .append("id", "s1")
            .append("warningHours", 72);
    var doc =
        new Document("_id", "log-3")
            .append("afterData", new Document("items", List.of(nested)).append("one", nested));
    assertThrows(RuntimeException.class, () -> converter.read(AuditLog.class, doc));

    var log = converter.read(AuditLog.class, sanitizer.sanitize(doc));
    var items = (List<?>) log.getAfterData().get("items");
    assertEquals(Map.of("id", "s1", "warningHours", 72), items.get(0));
    assertEquals(Map.of("id", "s1", "warningHours", 72), log.getAfterData().get("one"));
  }

  @Test
  void legacyArrayAndStringPayloadsAreWrapped() {
    var doc =
        new Document("_id", "log-4")
            .append("afterData", List.of("a", "b"))
            .append("beforeData", "text")
            .append("metadata", null);
    assertThrows(RuntimeException.class, () -> converter.read(AuditLog.class, doc));

    var log = converter.read(AuditLog.class, sanitizer.sanitize(doc));
    assertEquals(List.of("a", "b"), log.getAfterData().get("value"));
    assertEquals("text", log.getBeforeData().get("value"));
  }
}
