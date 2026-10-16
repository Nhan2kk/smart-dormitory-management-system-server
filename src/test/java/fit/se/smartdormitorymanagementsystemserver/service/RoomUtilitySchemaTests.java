package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.*;

import fit.se.smartdormitorymanagementsystemserver.models.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;

/**
 * Isolated in-memory database only: never loads Spring configuration, .env, PostgreSQL or Mongo.
 */
class RoomUtilitySchemaTests {
  static SessionFactory factory;

  @BeforeAll
  static void schema() {
    var cfg = new Configuration();
    for (var c :
        new Class<?>[] {
          RoomUtilityAccount.class,
          RoomUtilitySchedule.class,
          RoomUtilityBill.class,
          RoomUtilityPaymentAttempt.class,
          RoomUtilityHandover.class,
          RoomUtilityNotification.class,
          RoomUtilityReport.class,
          RoomUtilityViolation.class,
          RoomUtilityDisciplineProposal.class
        }) cfg.addAnnotatedClass(c);
    cfg.setPhysicalNamingStrategy(
        new org.hibernate.boot.model.naming.PhysicalNamingStrategySnakeCaseImpl());
    cfg.setProperty("hibernate.hbm2ddl.halt_on_error", "true");
    cfg.setProperty("hibernate.connection.driver_class", "org.h2.Driver");
    cfg.setProperty(
        "hibernate.connection.url", "jdbc:h2:mem:roomutility;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
    cfg.setProperty("hibernate.connection.username", "sa");
    cfg.setProperty("hibernate.connection.password", "");
    cfg.setProperty("hibernate.hbm2ddl.auto", "create-drop");
    factory = cfg.buildSessionFactory();
  }

  @AfterAll
  static void close() {
    if (factory != null) factory.close();
  }

  RoomUtilityBill bill(String room) {
    var b = new RoomUtilityBill();
    b.setId(UUID.randomUUID().toString());
    b.setRoomId(room);
    b.setRoomCode("A101");
    b.setPeriodFrom(Instant.parse("2026-01-01T00:00:00Z"));
    b.setPeriodTo(Instant.parse("2026-02-01T00:00:00Z"));
    b.setIssuedAt(Instant.now());
    b.setDueAt(Instant.now());
    b.setMemberIds("s1,s2");
    b.setAmount(BigDecimal.TEN);
    b.setStatus("PENDING");
    return b;
  }

  @Test
  void uniqueRoomPeriodPreventsDoubleBilling() {
    String room = UUID.randomUUID().toString();
    try (var s = factory.openSession()) {
      var tx = s.beginTransaction();
      s.persist(bill(room));
      tx.commit();
    }
    assertThrows(
        RuntimeException.class,
        () -> {
          try (var s = factory.openSession()) {
            var tx = s.beginTransaction();
            s.persist(bill(room));
            tx.commit();
          }
        });
  }

  @Test
  void accountVersionRejectsLostHandover() {
    String room = UUID.randomUUID().toString();
    try (var s = factory.openSession()) {
      var tx = s.beginTransaction();
      var a = new RoomUtilityAccount();
      a.setRoomId(room);
      a.setRepresentativeId("s1");
      s.persist(a);
      tx.commit();
    }
    try (var first = factory.openSession();
        var second = factory.openSession()) {
      var t1 = first.beginTransaction();
      var t2 = second.beginTransaction();
      var a = first.find(RoomUtilityAccount.class, room);
      var b = second.find(RoomUtilityAccount.class, room);
      a.setRepresentativeId("s2");
      t1.commit();
      b.setRepresentativeId("s3");
      assertThrows(RuntimeException.class, t2::commit);
    }
  }

  @Test
  void outboxAndBillRollbackTogether() {
    String id = UUID.randomUUID().toString();
    String billId;
    try (var s = factory.openSession()) {
      var tx = s.beginTransaction();
      var b = bill(id);
      billId = b.getId();
      s.persist(b);
      var n = new RoomUtilityNotification();
      n.setId(id);
      n.setRecipientIds("s1");
      n.setTitle("issued");
      n.setContent("content");
      n.setTargetPath("/student/utilities");
      n.setCreatedAt(Instant.now());
      s.persist(n);
      s.flush();
      tx.rollback();
    }
    try (var s = factory.openSession()) {
      assertNull(s.find(RoomUtilityBill.class, billId));
      assertNull(s.find(RoomUtilityNotification.class, id));
    }
  }
}
