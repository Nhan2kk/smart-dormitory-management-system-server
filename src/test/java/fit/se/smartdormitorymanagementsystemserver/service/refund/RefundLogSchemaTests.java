package fit.se.smartdormitorymanagementsystemserver.service.refund;

import static org.junit.jupiter.api.Assertions.*;

import fit.se.smartdormitorymanagementsystemserver.enums.RefundSource;
import fit.se.smartdormitorymanagementsystemserver.models.RefundLog;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;

/** Bảng refund_log trên H2 trong bộ nhớ: không nạp Spring, .env hay DB thật. */
class RefundLogSchemaTests {
  static SessionFactory factory;

  @BeforeAll
  static void schema() {
    var cfg = new Configuration();
    cfg.addAnnotatedClass(RefundLog.class);
    cfg.setPhysicalNamingStrategy(
        new org.hibernate.boot.model.naming.PhysicalNamingStrategySnakeCaseImpl());
    cfg.setProperty("hibernate.hbm2ddl.halt_on_error", "true");
    cfg.setProperty("hibernate.connection.driver_class", "org.h2.Driver");
    cfg.setProperty(
        "hibernate.connection.url", "jdbc:h2:mem:refundlog;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
    cfg.setProperty("hibernate.connection.username", "sa");
    cfg.setProperty("hibernate.connection.password", "");
    cfg.setProperty("hibernate.hbm2ddl.auto", "create-drop");
    factory = cfg.buildSessionFactory();
  }

  @AfterAll
  static void close() {
    if (factory != null) factory.close();
  }

  private static RefundLog log(String requestId) {
    var l = new RefundLog();
    l.setId(UUID.randomUUID().toString());
    l.setRefundCode("HT-" + UUID.randomUUID().toString().substring(0, 8));
    l.setSource(RefundSource.ROOM_CHECKOUT);
    l.setRequestId(requestId);
    l.setStudentId("s1");
    l.setAmount(new BigDecimal("2200000.00"));
    l.setRefundedAt(OffsetDateTime.now());
    return l;
  }

  @Test
  void savesAndPreventsSecondLogForSameRequest() {
    String request = UUID.randomUUID().toString();
    try (var s = factory.openSession()) {
      var tx = s.beginTransaction();
      s.persist(log(request));
      tx.commit();
    }
    assertThrows(
        RuntimeException.class,
        () -> {
          try (var s = factory.openSession()) {
            var tx = s.beginTransaction();
            s.persist(log(request));
            tx.commit();
          }
        });
  }
}
