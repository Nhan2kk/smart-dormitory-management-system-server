package fit.se.smartdormitorymanagementsystemserver.models;

import static org.junit.jupiter.api.Assertions.*;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import java.sql.*;
import java.util.*;
import java.nio.file.*;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/** A real PostgreSQL upgrade from the original scalar-ID schema, in a guarded Docker test database. */
@EnabledIfSystemProperty(named = "mapping.test.upgrade.jdbc-url", matches = "jdbc:postgresql://127\\.0\\.0\\.1:\\d+/mapping_upgrade_test")
class EntityRelationshipPostgresUpgradeTests {
    private static final String SCHEMA = "mapping_upgrade";
    record StoredLink(Class<?> source, Object sourceId, String accessor, Object targetId) {}

    @Test
    void existingRowsIdentifiersAndSchemaSurviveUpdateAndValidateRestarts() throws Exception {
        String url = System.getProperty("mapping.test.upgrade.jdbc-url");
        String username = System.getProperty("mapping.test.upgrade.username", "mapping_test");
        String password = System.getProperty("mapping.test.upgrade.password", "mapping-test-only");
        assertTrue(url.matches("jdbc:postgresql://127\\.0\\.0\\.1:\\d+/mapping_upgrade_test"));
        try (var connection = DriverManager.getConnection(url, username, password)) {
            assertEquals("mapping_upgrade_test", connection.getCatalog());
            try (var sql = connection.createStatement()) {
                sql.execute("drop schema if exists " + SCHEMA + " cascade");
                sql.execute("create schema " + SCHEMA);
            }
            connection.setSchema(SCHEMA);
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("entity-relationships-legacy-postgres.sql"));

            var links = new ArrayList<StoredLink>();
            String reportId;
            String grantId;
            // Validate first: writing fixtures cannot silently change the original schema.
            try (var factory = configuration(url, username, password, "validate").buildSessionFactory();
                    var session = factory.openSession()) {
                var tx = session.beginTransaction();
                var fixtures = new EntityRelationshipMappingTests.Fixtures(session);
                var references = new EntityReferenceResolver(session);
                for (String row : Files.readAllLines(Path.of("src/test/resources/entity-relationships.tsv"))) {
                    String[] parts = row.split("\t");
                    String pkg = "fit.se.smartdormitorymanagementsystemserver.models.";
                    Class<?> sourceType = Class.forName(pkg + parts[0]);
                    Class<?> targetType = Class.forName(pkg + parts[2]);
                    Object target = fixtures.persist(targetType);
                    Object source = fixtures.build(sourceType);
                    Object targetId = factory.getPersistenceUnitUtil().getIdentifier(target);
                    new EntityRelationshipMappingTests.Relationship(sourceType, parts[1], targetType, parts[3])
                            .assign(source, references.reference(targetType, targetId));
                    session.persist(source);
                    session.flush();
                    links.add(new StoredLink(sourceType, factory.getPersistenceUnitUtil().getIdentifier(source), parts[3], targetId));
                }
                var report = (RoomUtilityReport) fixtures.build(RoomUtilityReport.class);
                report.setRepresentativeId("");
                session.persist(report);
                reportId = report.getId();
                var grant = (RolePermission) fixtures.build(RolePermission.class);
                grant.setGrantedBy("SYSTEM");
                session.persist(grant);
                grantId = grant.getId();
                var orphanBill = (Bill) fixtures.build(Bill.class);
                orphanBill.setStudent(references.student("legacy-missing-student"));
                session.persist(orphanBill);
                session.flush();
                tx.commit();
            }

            var dataBefore = dataSnapshot(connection);
            var schemaBefore = schemaSnapshot(connection);
            try (var factory = configuration(url, username, password, "update").buildSessionFactory();
                    var session = factory.openSession()) {
                for (var link : links) {
                    Object source = session.find(link.source(), link.sourceId());
                    assertNotNull(source);
                    assertEquals(link.targetId(), link.source().getMethod(link.accessor()).invoke(source));
                }
                assertEquals("", session.find(RoomUtilityReport.class, reportId).representativeId());
                assertEquals("SYSTEM", session.find(RolePermission.class, grantId).getGrantedBy());
            }
            assertEquals(dataBefore, dataSnapshot(connection), "A mapping deployment must not rewrite or delete existing values");
            assertSameSchema(schemaBefore, schemaSnapshot(connection));

            try (SessionFactory validated = configuration(url, username, password, "validate").buildSessionFactory()) {
                assertEquals(53, validated.getMetamodel().getEntities().size());
            }
            assertEquals(dataBefore, dataSnapshot(connection));
            assertSameSchema(schemaBefore, schemaSnapshot(connection));

            // The read-only orphan check must diagnose the legacy ID without deleting it.
            String orphanQuery = Files.readString(Path.of("src/main/resources/database/relationship_orphans_check.sql"));
            int orphans = 0;
            try (var statement = connection.createStatement(); var rows = statement.executeQuery(orphanQuery)) {
                while (rows.next()) {
                    orphans++;
                    assertEquals("bills.student_id", rows.getString("relationship"));
                    assertEquals("legacy-missing-student", rows.getString("referenced_id"));
                }
            }
            assertEquals(1, orphans);
            assertEquals(dataBefore, dataSnapshot(connection));
            long rows = dataBefore.values().stream().mapToLong(List::size).sum();
            System.out.println("PostgreSQL upgrade preserved " + dataBefore.size() + " tables, " + rows
                    + " rows and " + links.size() + " relationship IDs across update and validate restarts");
        }
    }

    private Configuration configuration(String url, String username, String password, String action) throws Exception {
        return EntityRelationshipSchemaTests.configuration("unused_postgres_upgrade")
                .setProperty("hibernate.connection.driver_class", "org.postgresql.Driver")
                .setProperty("hibernate.connection.url", url)
                .setProperty("hibernate.connection.username", username)
                .setProperty("hibernate.connection.password", password)
                .setProperty("hibernate.connection.pool_size", "2")
                .setProperty("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                .setProperty("hibernate.default_schema", SCHEMA)
                .setProperty("hibernate.hbm2ddl.auto", action);
    }

    private void assertSameSchema(List<String> before, List<String> after) {
        var removed = new TreeSet<>(before);
        removed.removeAll(after);
        var added = new TreeSet<>(after);
        added.removeAll(before);
        assertTrue(removed.isEmpty() && added.isEmpty(), () -> "Removed: " + removed + "\nAdded: " + added);
    }

    private Map<String, List<List<String>>> dataSnapshot(Connection connection) throws Exception {
        var result = new TreeMap<String, List<List<String>>>();
        var tables = new ArrayList<String>();
        try (var rows = connection.getMetaData().getTables(connection.getCatalog(), SCHEMA, "%", new String[] {"TABLE"})) {
            while (rows.next()) tables.add(rows.getString("TABLE_NAME"));
        }
        assertTrue(tables.size() >= 53);
        for (String table : tables) {
            assertTrue(table.matches("[a-z0-9_]+"));
            var values = new ArrayList<List<String>>();
            try (var query = connection.createStatement(); var rows = query.executeQuery("select * from " + SCHEMA + "." + table)) {
                while (rows.next()) {
                    var cells = new ArrayList<String>();
                    for (int column = 1; column <= rows.getMetaData().getColumnCount(); column++) cells.add(rows.getString(column));
                    values.add(cells);
                }
            }
            values.sort(Comparator.comparing(Object::toString));
            result.put(table, values);
        }
        return result;
    }

    private List<String> schemaSnapshot(Connection connection) throws Exception {
        String sql = """
                select 'COLUMN|' || c.relname || '|' || a.attname || '|' || format_type(a.atttypid,a.atttypmod)
                    || '|' || a.attnotnull || '|' || coalesce(pg_get_expr(d.adbin,d.adrelid),'') as definition
                from pg_attribute a join pg_class c on c.oid=a.attrelid
                join pg_namespace n on n.oid=c.relnamespace
                left join pg_attrdef d on d.adrelid=a.attrelid and d.adnum=a.attnum
                where n.nspname=? and c.relkind='r' and a.attnum>0 and not a.attisdropped
                union all
                select 'CONSTRAINT|' || t.relname || '|' || c.conname || '|' || pg_get_constraintdef(c.oid)
                from pg_constraint c join pg_class t on t.oid=c.conrelid join pg_namespace n on n.oid=t.relnamespace
                where n.nspname=?
                union all
                select 'INDEX|' || tablename || '|' || indexname || '|' || indexdef from pg_indexes where schemaname=?
                order by definition
                """;
        var result = new ArrayList<String>();
        try (var query = connection.prepareStatement(sql)) {
            for (int parameter = 1; parameter <= 3; parameter++) query.setString(parameter, SCHEMA);
            try (var rows = query.executeQuery()) { while (rows.next()) result.add(rows.getString(1)); }
        }
        return result;
    }
}
