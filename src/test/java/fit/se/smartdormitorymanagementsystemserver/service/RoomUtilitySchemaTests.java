package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.*;

import fit.se.smartdormitorymanagementsystemserver.models.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.*;

/**
 * Isolated in-memory database only: never loads Spring configuration, .env, PostgreSQL or Mongo.
 */
class RoomUtilitySchemaTests {
  static SessionFactory factory;

  @BeforeAll
  static void schema() throws Exception {
    var cfg = fit.se.smartdormitorymanagementsystemserver.models.EntityRelationshipSchemaTests.configuration("roomutility");
    factory = cfg.buildSessionFactory();
  }

  @AfterAll
  static void close() {
    if (factory != null) factory.close();
  }

  RoomUtilityBill bill(org.hibernate.Session session, String room) {
    var b = new RoomUtilityBill();
    b.setId(UUID.randomUUID().toString());
    b.setRoom(session.getReference(Room.class, room));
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
      s.persist(bill(s, room));
      tx.commit();
    }
    assertThrows(
        RuntimeException.class,
        () -> {
          try (var s = factory.openSession()) {
            var tx = s.beginTransaction();
            s.persist(bill(s, room));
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
      a.setRoom(s.getReference(Room.class, room));
      a.setRepresentative(s.getReference(Student.class, "s1"));
      s.persist(a);
      tx.commit();
    }
    try (var first = factory.openSession();
        var second = factory.openSession()) {
      var t1 = first.beginTransaction();
      var t2 = second.beginTransaction();
      var a = first.find(RoomUtilityAccount.class, room);
      var b = second.find(RoomUtilityAccount.class, room);
      a.setRepresentative(first.getReference(Student.class, "s2"));
      t1.commit();
      b.setRepresentative(second.getReference(Student.class, "s3"));
      assertThrows(RuntimeException.class, t2::commit);
    }
  }

  @Test
  void outboxAndBillRollbackTogether() {
    String id = UUID.randomUUID().toString();
    String billId;
    try (var s = factory.openSession()) {
      var tx = s.beginTransaction();
      var b = bill(s, id);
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
