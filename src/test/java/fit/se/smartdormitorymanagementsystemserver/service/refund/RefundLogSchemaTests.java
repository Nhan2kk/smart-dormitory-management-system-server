package fit.se.smartdormitorymanagementsystemserver.service.refund;

import static org.junit.jupiter.api.Assertions.*;

import fit.se.smartdormitorymanagementsystemserver.enums.RefundSource;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.RefundLog;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.*;

/** Bảng refund_log trên H2 trong bộ nhớ: không nạp Spring, .env hay DB thật. */
class RefundLogSchemaTests {
  static SessionFactory factory;

  @BeforeAll
  static void schema() throws Exception {
    var cfg = fit.se.smartdormitorymanagementsystemserver.models.EntityRelationshipSchemaTests.configuration("refundlog");
    factory = cfg.buildSessionFactory();
  }

  @AfterAll
  static void close() {
    if (factory != null) factory.close();
  }

  private static RefundLog log(org.hibernate.Session session, String requestId) {
    var l = new RefundLog();
    l.setId(UUID.randomUUID().toString());
    l.setRefundCode("HT-" + UUID.randomUUID().toString().substring(0, 8));
    l.setSource(RefundSource.ROOM_CHECKOUT);
    l.setRequestId(requestId);
    l.setStudent(session.getReference(Student.class, "s1"));
    l.setAmount(new BigDecimal("2200000.00"));
    l.setRefundedAt(OffsetDateTime.now());
    return l;
  }

  @Test
  void savesAndPreventsSecondLogForSameRequest() {
    String request = UUID.randomUUID().toString();
    try (var s = factory.openSession()) {
      var tx = s.beginTransaction();
      s.persist(log(s, request));
      tx.commit();
    }
    assertThrows(
        RuntimeException.class,
        () -> {
          try (var s = factory.openSession()) {
            var tx = s.beginTransaction();
            s.persist(log(s, request));
            tx.commit();
          }
        });
  }
}
