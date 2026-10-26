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

  /** Bản ghi cha thật (phòng, sinh viên), vì các cột tham chiếu đều có khóa ngoại. */
  static String persisted(Class<?> type) {
    try (var s = factory.openSession()) {
      var tx = s.beginTransaction();
      Object entity = new fit.se.smartdormitorymanagementsystemserver.models.EntityRelationshipMappingTests.Fixtures(s).persist(type);
      tx.commit();
      return (String) factory.getPersistenceUnitUtil().getIdentifier(entity);
    } catch (Exception error) {
      throw new IllegalStateException(error);
    }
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
    String room = persisted(Room.class);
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
    String room = persisted(Room.class);
    String firstRepresentative = persisted(Student.class);
    String secondRepresentative = persisted(Student.class);
    String thirdRepresentative = persisted(Student.class);
    try (var s = factory.openSession()) {
      var tx = s.beginTransaction();
      var a = new RoomUtilityAccount();
      a.setRoom(s.getReference(Room.class, room));
      a.setRepresentative(s.getReference(Student.class, firstRepresentative));
      s.persist(a);
      tx.commit();
    }
    try (var first = factory.openSession();
        var second = factory.openSession()) {
      var t1 = first.beginTransaction();
      var t2 = second.beginTransaction();
      var a = first.find(RoomUtilityAccount.class, room);
      var b = second.find(RoomUtilityAccount.class, room);
      a.setRepresentative(first.getReference(Student.class, secondRepresentative));
      t1.commit();
      b.setRepresentative(second.getReference(Student.class, thirdRepresentative));
      assertThrows(RuntimeException.class, t2::commit);
    }
  }

  @Test
  void outboxAndBillRollbackTogether() {
    String id = UUID.randomUUID().toString();
    String room = persisted(Room.class);
    String billId;
    try (var s = factory.openSession()) {
      var tx = s.beginTransaction();
      var b = bill(s, room);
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
