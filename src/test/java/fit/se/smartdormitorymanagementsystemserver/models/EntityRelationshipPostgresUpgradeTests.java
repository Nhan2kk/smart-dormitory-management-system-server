package fit.se.smartdormitorymanagementsystemserver.models;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import java.sql.*;
import java.util.*;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * Real PostgreSQL upgrade from the original scalar-ID schema to the fully connected model:
 * transactional migration (columns/data/foreign keys) → validate, in a guarded Docker database.
 */
@EnabledIfSystemProperty(named = "mapping.test.upgrade.jdbc-url", matches = "jdbc:postgresql://127\\.0\\.0\\.1:\\d+/mapping_upgrade_test")
class EntityRelationshipPostgresUpgradeTests {
    private static final String SCHEMA = "mapping_upgrade";
    private static final Path MIGRATION = Path.of("scripts/migrate-connect-all-tables.sql");

    @Test
    void legacyDatabaseIsMigratedToForeignKeysWithoutLosingRows() throws Exception {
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
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("entity-relationships-legacy-data.sql"));

            // 1. A dangling reference stops the migration and leaves every row untouched.
            try (var sql = connection.createStatement()) {
                sql.execute("insert into bills (id, amount, bill_type, created_at, source_id, source_type, status, title, updated_at, student_id) "
                        + "values ('BL-ORPHAN', 1, 'MAINTENANCE_COST', now(), 'M1', 'SUPPORT_MAINTENANCE_REQUEST', 'PENDING', 'x', now(), 'missing-student')");
            }
            var beforeFailedRun = dataSnapshot(connection);
            var failure = assertThrows(SQLException.class, () -> migrate(connection));
            assertTrue(failure.getMessage().contains("bills.student_id"), failure.getMessage());
            assertEquals(beforeFailedRun, dataSnapshot(connection), "A failed migration must not change any data");
            try (var sql = connection.createStatement()) {
                sql.execute("delete from bills where id = 'BL-ORPHAN'");
            }

            // 2. The migration converts the legacy values; running it twice is harmless.
            var rowsBefore = rowCounts(connection);
            var legacyBefore = legacyValues(connection);
            migrate(connection);
            migrate(connection);
            assertEquals("SYSTEM", scalar(connection, "select granted_by from role_permissions where id = 'RP1'"));
            assertNull(scalar(connection, "select granted_by_user_id from role_permissions where id = 'RP1'"));
            assertEquals("U-ADMIN", scalar(connection, "select granted_by from role_permissions where id = 'RP3'"));
            assertEquals("RBAC_V1", scalar(connection, "select configuration_id from role_permissions where id = 'RP1'"));
            assertEquals("RBAC_STUDENT_V1", scalar(connection, "select configuration_id from role_permissions where id = 'RP2'"));
            assertNull(scalar(connection, "select representative_id from room_utility_report where id = 'REP-BLANK'"));
            assertEquals("U-S1", scalar(connection, "select representative_id from room_utility_report where id = 'REP-SET'"));
            assertEquals("admin", scalar(connection, "select created_by from regulation_documents where id = 'RD1'"));
            assertEquals("U-ADMIN", scalar(connection, "select created_by_user_id from regulation_documents where id = 'RD1'"));
            assertEquals("deleted-user", scalar(connection, "select created_by from regulation_documents where id = 'RD2'"), "Historical actor labels must survive");
            assertEquals("admin", scalar(connection, "select created_by from utility_tariff_version where id = 'TV1'"));
            assertEquals("emp1", scalar(connection, "select activated_by from utility_tariff_version where id = 'TV1'"));

            // 3. The migration itself creates every FK; validate accepts it without automatic DDL. No row/value is lost.
            try (SessionFactory updated = configuration(url, username, password, "validate").buildSessionFactory();
                    var session = updated.openSession()) {
                assertEquals("", session.find(RoomUtilityReport.class, "REP-BLANK").representativeId());
                assertNull(session.find(RolePermission.class, "RP1").grantedById());
                assertEquals("U-ADMIN", session.find(RegulationDocument.class, "RD1").createdById());
                assertEquals("DEV-UNREGISTERED", session.find(IotIncident.class, "I1").getDeviceId());
                assertEquals(fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityPolicy.DEFAULT,
                        fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityPolicy.of(
                                session.find(RoomUtilitySchedule.class, "DEFAULT")));
                for (var entity : updated.getMetamodel().getEntities()) {
                    session.createQuery("from " + entity.getName(), entity.getJavaType()).getResultList();
                }
            }
            try (SessionFactory validated = configuration(url, username, password, "validate").buildSessionFactory()) {
                assertEquals(53, validated.getMetamodel().getEntities().size());
            }
            rowsBefore.merge("room_utility_schedule", 1L, Long::sum);
            assertEquals(rowsBefore, rowCounts(connection), "Upgrading keeps every row and adds one internal DEFAULT snapshot");
            assertEquals(legacyBefore, legacyValues(connection), "All original values survive, except the documented blank representative sentinel");

            // The independent read-only inventory covers the deployed schema and must find no orphans.
            try (var sql = connection.createStatement(); var result = sql.executeQuery(Files.readString(
                    Path.of("src/main/resources/database/relationship_orphans_check.sql")))) {
                assertFalse(result.next(), "All migrated FK references must exist");
            }

            // 4. Every table now takes part in one connected foreign-key graph.
            var graph = ForeignKeyGraph.read(connection, SCHEMA);
            assertEquals(Set.of(), graph.tablesWithoutForeignKeys(), "Every table must have a foreign key");
            assertEquals(1, graph.components().size(), () -> "Disconnected groups: " + graph.components());
            assertEquals(148, graph.edges().size(), "Count real FK constraints rather than distinct table pairs");
            System.out.println("PostgreSQL upgrade: " + rowsBefore.size() + " tables, "
                    + rowsBefore.values().stream().mapToLong(Long::longValue).sum() + " rows, "
                    + graph.edges().size() + " foreign keys, 1 connected graph");
        }
    }

    /** Runs the migration as one simple-protocol statement so its DO block and transaction stay intact. */
    private void migrate(Connection connection) throws Exception {
        try (var sql = connection.createStatement()) {
            sql.execute("set search_path to " + SCHEMA);
            sql.execute(Files.readString(MIGRATION).replace("public.", SCHEMA + ".").replace("'public.'", "'" + SCHEMA + ".'"));
        } finally {
            if (!connection.getAutoCommit()) connection.rollback();
            try (var sql = connection.createStatement()) { sql.execute("rollback"); } catch (SQLException ignored) { }
        }
    }

    private static Object scalar(Connection connection, String query) throws Exception {
        try (var sql = connection.createStatement(); var rows = sql.executeQuery(query)) {
            assertTrue(rows.next(), query);
            return rows.getObject(1);
        }
    }


    /** Compare every legacy column, excluding only newly added references and normalizing the documented blank sentinel. */
    private Map<String, List<String>> legacyValues(Connection connection) throws Exception {
        var result = new TreeMap<String, List<String>>();
        for (String table : dataSnapshot(connection).keySet()) {
            var values = new ArrayList<String>();
            String json = "to_jsonb(t) - ARRAY['granted_by_user_id','configuration_id','updated_by','created_by_user_id','activated_by_user_id']";
            // Only these tables have new columns with generic names; retain other tables' original configuration_id.
            if (!Set.of("role_permissions", "chat_ai_configurations", "campaign_reminder_configurations",
                    "regulation_documents", "utility_tariff_version").contains(table)) json = "to_jsonb(t)";
            if (table.equals("room_utility_report")) json += " || jsonb_build_object('representative_id', nullif(t.representative_id, ''))";
            try (var sql = connection.createStatement(); var rows = sql.executeQuery("select (" + json + ")::text from " + SCHEMA + "." + table + " t" + (table.equals("room_utility_schedule") ? " where t.id <> 'DEFAULT'" : ""))) {
                while (rows.next()) values.add(rows.getString(1));
            }
            Collections.sort(values);
            result.put(table, values);
        }
        return result;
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

    private Map<String, Long> rowCounts(Connection connection) throws Exception {
        var counts = new TreeMap<String, Long>();
        for (String table : dataSnapshot(connection).keySet()) {
            counts.put(table, ((Number) scalar(connection, "select count(*) from " + SCHEMA + "." + table)).longValue());
        }
        return counts;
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
}
