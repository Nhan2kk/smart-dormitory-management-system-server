package fit.se.smartdormitorymanagementsystemserver.models;

import static org.junit.jupiter.api.Assertions.*;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.service.*;
import jakarta.persistence.*;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import org.hibernate.Hibernate;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.*;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.classreading.CachingMetadataReaderFactory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

/** Real Hibernate persistence and query behavior, with no application context or external database. */
class EntityRelationshipMappingTests {
    static SessionFactory factory;
    static List<Relationship> relationships;
    static final AtomicLong sequence = new AtomicLong(10000);

    record Relationship(Class<?> source, String property, Class<?> target, String accessor) {
        Field field() throws Exception { return source.getDeclaredField(property); }
        void assign(Object source, Object target) throws Exception {
            source.getClass().getMethod("set" + Character.toUpperCase(property.charAt(0)) + property.substring(1),
                    this.target).invoke(source, target);
        }
    }

    @BeforeAll
    static void schema() throws Exception {
        factory = EntityRelationshipSchemaTests.configuration("relationship_mapping").buildSessionFactory();
        relationships = Files.readAllLines(Path.of("src/test/resources/entity-relationships.tsv")).stream()
                .map(line -> line.split("\t"))
                .map(parts -> {
                    try {
                        String pkg = "fit.se.smartdormitorymanagementsystemserver.models.";
                        return new Relationship(Class.forName(pkg + parts[0]), parts[1],
                                Class.forName(pkg + parts[2]), parts[3]);
                    } catch (ClassNotFoundException error) { throw new IllegalStateException(error); }
                }).toList();
    }

    @AfterAll
    static void close() { if (factory != null) factory.close(); }

    @TestFactory
    Stream<DynamicTest> relationshipsRoundTripWithoutLoadingTheTargetToReadItsId() {
        return relationships.stream().map(r -> DynamicTest.dynamicTest(r.source.getSimpleName() + "." + r.property,
                () -> {
                    try (var session = factory.openSession()) {
                        var tx = session.beginTransaction();
                        var fixtures = new Fixtures(session);
                        Object source = fixtures.build(r.source);
                        Object target = fixtures.persist(r.target);
                        Object targetId = id(target);
                        r.assign(source, new EntityReferenceResolver(session).reference(r.target, targetId));
                        session.persist(source);
                        session.flush();
                        Object sourceId = id(source);
                        session.clear();
                        Object loaded = session.find(r.source, sourceId);
                        var stats = factory.getStatistics();
                        long before = stats.getPrepareStatementCount();
                        assertEquals(targetId, r.source.getMethod(r.accessor).invoke(loaded));
                        assertEquals(before, stats.getPrepareStatementCount(), "Reading an ID must not issue SQL");
                        Field field = r.field();
                        field.setAccessible(true);
                        Object proxy = field.get(loaded);
                        assertFalse(Hibernate.isInitialized(proxy), "The target must remain lazy");
                        Hibernate.initialize(proxy);
                        assertEquals(targetId, id(proxy));
                        tx.rollback();
                    }
                }));
    }

    @TestFactory
    Stream<DynamicTest> legacyDanglingIdsCanStillBeStoredReadAndQueried() {
        return relationships.stream().map(r -> DynamicTest.dynamicTest("orphan " + r.source.getSimpleName() + "." + r.property,
                () -> {
                    try (var session = factory.openSession()) {
                        var tx = session.beginTransaction();
                        Object source = new Fixtures(session).build(r.source);
                        Object missingId = r.target == SepayTransaction.class ? sequence.incrementAndGet() : UUID.randomUUID().toString();
                        var resolver = new EntityReferenceResolver(session);
                        long before = factory.getStatistics().getPrepareStatementCount();
                        Object reference = resolver.reference(r.target, missingId);
                        assertEquals(before, factory.getStatistics().getPrepareStatementCount());
                        r.assign(source, reference);
                        session.persist(source);
                        session.flush();
                        Object sourceId = id(source);
                        session.clear();
                        Object loaded = session.find(r.source, sourceId);
                        assertEquals(missingId, r.source.getMethod(r.accessor).invoke(loaded));
                        var cb = session.getCriteriaBuilder();
                        var query = cb.createQuery(Object.class);
                        var root = query.from(r.source);
                        query.select(root).where(cb.equal(root.get(r.property).get("id"), missingId));
                        assertEquals(1, session.createQuery(query).getResultList().size(), "ID predicates must preserve dangling references");
                        session.detach(loaded);
                        Object merged = session.merge(loaded);
                        session.flush();
                        assertEquals(missingId, r.source.getMethod(r.accessor).invoke(merged), "Merge must preserve the stored identifier");
                        tx.rollback();
                    }
                }));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void allJpaRepositoryMethodsAndJpqlQueriesAreValidated() throws Exception {
        try (var session = factory.openSession()) {
            var repositories = new JpaRepositoryFactory(session);
            var metadata = new CachingMetadataReaderFactory();
            int checked = 0;
            for (var resource : new PathMatchingResourcePatternResolver().getResources(
                    "classpath*:fit/se/smartdormitorymanagementsystemserver/repository/*Repository.class")) {
                Class<?> type = Class.forName(metadata.getMetadataReader(resource).getClassMetadata().getClassName());
                if (JpaRepository.class.isAssignableFrom(type)) {
                    repositories.getRepository((Class) type);
                    checked++;
                }
            }
            assertTrue(checked >= 40, "The whole JPA repository package must be validated");
        }
    }

    @Test
    void emptyReportRepresentativeAndSystemGrantRemainLiteralValues() throws Exception {
        try (var session = factory.openSession()) {
            var tx = session.beginTransaction();
            var fixtures = new Fixtures(session);
            var report = (RoomUtilityReport) fixtures.build(RoomUtilityReport.class);
            report.setRepresentativeId("");
            session.persist(report);
            var grant = (RolePermission) fixtures.build(RolePermission.class);
            grant.setGrantedBy("SYSTEM");
            session.persist(grant);
            session.flush();
            session.clear();
            assertEquals("", session.find(RoomUtilityReport.class, report.getId()).representativeId());
            assertEquals("SYSTEM", session.find(RolePermission.class, grant.getId()).getGrantedBy());
            tx.rollback();
        }
    }

    @Test
    void sharedPrimaryKeyConfigurationCanBeMergedAsAnUpdate() throws Exception {
        try (var session = factory.openSession()) {
            var tx = session.beginTransaction();
            var fixtures = new Fixtures(session);
            var original = (UserPermissionConfiguration) fixtures.persist(UserPermissionConfiguration.class);
            var actor = (User) fixtures.persist(User.class);
            String userId = original.userId();
            session.flush();
            session.clear();
            var replacement = new UserPermissionConfiguration();
            var references = new EntityReferenceResolver(session);
            replacement.setUser(references.user(userId));
            replacement.setConfiguredBy(references.user(actor.getId()));
            session.merge(replacement);
            session.flush();
            session.clear();
            assertEquals(actor.getId(), session.find(UserPermissionConfiguration.class, userId).configuredById());
            assertEquals(1L, session.createQuery("select count(c) from UserPermissionConfiguration c", Long.class).getSingleResult());
            tx.rollback();
        }
    }

    @Test
    void resolverPreservesBlankIdentifiersAndDetachedIdAccessDoesNotLoadTheTarget() throws Exception {
        Object loaded;
        try (var session = factory.openSession()) {
            var tx = session.beginTransaction();
            var references = new EntityReferenceResolver(session);
            long before = factory.getStatistics().getPrepareStatementCount();
            assertNull(references.student(null));
            assertEquals("", references.student("").getId());
            assertEquals(before, factory.getStatistics().getPrepareStatementCount());
            var bill = (Bill) new Fixtures(session).persist(Bill.class);
            session.flush();
            String billId = bill.getId();
            session.clear();
            loaded = session.find(Bill.class, billId);
            session.detach(loaded);
            assertDoesNotThrow(() -> ((Bill) loaded).studentId());
            assertDoesNotThrow(loaded::toString);
            assertDoesNotThrow(loaded::hashCode);
            tx.rollback();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void reconciliationSearchKeepsRowsWhoseOtherPaymentRelationsAreNull() throws Exception {
        try (var session = factory.openSession()) {
            var tx = session.beginTransaction();
            var fixtures = new Fixtures(session);
            var registration = (Registration) fixtures.persist(Registration.class);
            var bill = (Bill) fixtures.persist(Bill.class);
            var roomBill = (RoomUtilityBill) fixtures.persist(RoomUtilityBill.class);
            for (int kind = 0; kind < 3; kind++) {
                var payment = (SepayTransaction) fixtures.build(SepayTransaction.class);
                payment.setAttemptId("attempt");
                payment.setCode("needle");
                if (kind == 0) payment.setRegistration(registration);
                if (kind == 1) payment.setBill(bill);
                if (kind == 2) payment.setRoomUtilityBill(roomBill);
                session.persist(payment);
            }
            session.flush();
            var repositories = new JpaRepositoryFactory(session);
            var payments = repositories.getRepository(fit.se.smartdormitorymanagementsystemserver.repository.SepayTransactionRepository.class);
            var service = new fit.se.smartdormitorymanagementsystemserver.service.payment.SepayReconciliationService(
                    payments, null, null,
                    repositories.getRepository(fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository.class),
                    repositories.getRepository(fit.se.smartdormitorymanagementsystemserver.repository.BillRepository.class),
                    repositories.getRepository(fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository.class),
                    null, null, null);
            var method = service.getClass().getDeclaredMethod("specification",
                    fit.se.smartdormitorymanagementsystemserver.enums.SepayTransactionStatus.class, String.class);
            method.setAccessible(true);
            for (String keyword : List.of("needle", registration.getId(), bill.getId(), roomBill.getId())) {
                var spec = (org.springframework.data.jpa.domain.Specification<SepayTransaction>) method.invoke(service, null, keyword);
                assertEquals("needle".equals(keyword) ? 3 : 1, payments.findAll(spec).size());
            }
            tx.rollback();
        }
    }

    @Test
    void applicationSpecificationsExecuteWithStudentRelations() throws Exception {
        try (var session = factory.openSession()) {
            var tx = session.beginTransaction();
            var fixtures = new Fixtures(session);
            var student = (Student) fixtures.persist(Student.class);
            student.setFullName("Needle Student");
            student.setEnrollmentDate(LocalDate.of(2025, 9, 1));
            var record = (ResidencyRecord) fixtures.build(ResidencyRecord.class);
            record.setStudent(student);
            session.persist(record);
            var registration = (Registration) fixtures.build(Registration.class);
            registration.setStudent(student);
            var campaign = (RegistrationCampaign) fixtures.persist(RegistrationCampaign.class);
            campaign.setRegistrationStart(OffsetDateTime.now(ZoneOffset.UTC).minusDays(2));
            campaign.setRegistrationEnd(OffsetDateTime.now(ZoneOffset.UTC).plusDays(2));
            registration.setCampaign(campaign);
            session.persist(registration);
            var bill = (Bill) fixtures.build(Bill.class);
            bill.setStudent(student);
            session.persist(bill);
            session.flush();

            var repositories = new JpaRepositoryFactory(session);
            var students = repositories.getRepository(StudentRepository.class);
            var registrations = repositories.getRepository(RegistrationRepository.class);
            var records = repositories.getRepository(ResidencyRecordRepository.class);
            var bills = repositories.getRepository(BillRepository.class);
            var resolver = new StudentResidencyResolver(session);
            assertEquals(StudentResidencyResolver.REGISTERING, resolver.resolve(student));
            for (String status : StudentResidencyResolver.ALL) {
                boolean containsStudent = students.findAll(resolver.filter(status)).stream()
                        .anyMatch(row -> row.getId().equals(student.getId()));
                assertEquals(StudentResidencyResolver.REGISTERING.equals(status), containsStudent, status);
            }
            var references = new EntityReferenceResolver(session);
            var residency = new ResidencyRecordService(references, records, students, registrations);
            assertEquals(List.of(record.getId()), residency.getRecords(
                    0, 20, student.getId(), "needle", null, "2025-2026").content().stream()
                    .map(row -> row.id()).toList());

            var current = org.mockito.Mockito.mock(CurrentUserService.class);
            org.mockito.Mockito.when(current.getCurrentStudent()).thenReturn(student);
            var billing = new BillService(bills, current, null, null);
            assertEquals(List.of(bill.getId()), billing.getMine(0, 20, null).content().stream()
                    .map(row -> row.id()).toList());
            assertEquals(List.of(bill.getId()), billing.search(0, 20, student.getId(), null, null, null)
                    .content().stream().map(row -> row.id()).toList());

            var representative = new RegistrationRepresentativeService(registrations,
                    repositories.getRepository(RegistrationCampaignRepository.class),
                    repositories.getRepository(RoomRepository.class), students,
                    repositories.getRepository(UserRepository.class),
                    repositories.getRepository(BedRepository.class),
                    repositories.getRepository(RoomUtilityAccountRepository.class), current);
            var request = new fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationRepresentativeDtos.Search(
                    0, 20, "needle", campaign.getId(), registration.getRoom().getId());
            assertEquals(List.of(registration.getId()), representative.search(request).content().stream()
                    .map(row -> row.id()).toList());

            var dashboard = new AdminDashboardQueryRepository(session);
            bill.setDueDate(OffsetDateTime.now(ZoneOffset.UTC).minusDays(1));
            Object[] overdue = dashboard.sumOverdueBills(OffsetDateTime.now(ZoneOffset.UTC));
            assertEquals(0, BigDecimal.ONE.compareTo((BigDecimal) overdue[0]));
            assertEquals(1L, overdue[1]);
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            student.setEndDate(today.plusDays(2));
            registration.getBed().setStatus(fit.se.smartdormitorymanagementsystemserver.enums.BedStatus.OCCUPIED);
            registration.getBed().setStudent(student);
            assertEquals(1L, dashboard.countResidentsExpiringBetween(today, today.plusDays(7)));
            tx.rollback();
        }
    }

    static Object id(Object entity) throws Exception {
        for (Class<?> type = entity.getClass(); type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) if (field.isAnnotationPresent(Id.class)) {
                field.setAccessible(true);
                // Read proxy identifiers through Hibernate, without initializing the proxy.
                return factory.getPersistenceUnitUtil().getIdentifier(entity);
            }
        }
        throw new IllegalArgumentException("Missing @Id: " + entity.getClass());
    }

    /** Minimal valid rows; required parent rows are persisted first. */
    static class Fixtures {
        private final Session session;
        Fixtures(Session session) { this.session = session; }

        Object persist(Class<?> type) throws Exception {
            Object entity = build(type);
            session.persist(entity);
            return entity;
        }

        Object build(Class<?> type) throws Exception {
            Object entity = type.getDeclaredConstructor().newInstance();
            for (Class<?> current = type; current != Object.class; current = current.getSuperclass()) {
                for (Field field : current.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers())) continue;
                    // Hibernate initializes optimistic-lock versions; assigning a wrapper version
                    // here would incorrectly make a brand-new fixture look detached.
                    if (field.isAnnotationPresent(Version.class)) continue;
                    field.setAccessible(true);
                    if (field.get(entity) != null) continue;
                    var column = field.getAnnotation(Column.class);
                    if (field.isAnnotationPresent(Id.class) || column != null && !column.nullable()) {
                        field.set(entity, value(field.getType(), column == null ? 36 : column.length()));
                    }
                    var join = field.getAnnotation(JoinColumn.class);
                    if (join != null && !join.nullable()) {
                        Object parent = persist(field.getType());
                        String setter = "set" + Character.toUpperCase(field.getName().charAt(0)) + field.getName().substring(1);
                        type.getMethod(setter, field.getType()).invoke(entity, parent);
                    }
                }
            }
            return entity;
        }

        private Object value(Class<?> type, int length) {
            if (type == String.class) return UUID.randomUUID().toString().replace("-", "").substring(0, Math.min(length, 32));
            if (type == Long.class || type == long.class) return sequence.incrementAndGet();
            if (type == Integer.class || type == int.class) return 1;
            if (type == Double.class || type == double.class) return 1.0;
            if (type == BigDecimal.class) return BigDecimal.ONE;
            if (type == LocalDate.class) return LocalDate.of(2026, 1, 1);
            if (type == OffsetDateTime.class) return OffsetDateTime.parse("2026-01-01T00:00:00Z");
            if (type == Instant.class) return Instant.parse("2026-01-01T00:00:00Z");
            if (type.isEnum()) return type.getEnumConstants()[0];
            throw new IllegalArgumentException("Missing fixture value: " + type);
        }
    }
}
