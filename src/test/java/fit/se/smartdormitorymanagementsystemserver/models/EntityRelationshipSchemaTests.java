package fit.se.smartdormitorymanagementsystemserver.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.Entity;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DatabaseMetaData;
import java.util.ArrayList;
import java.util.TreeSet;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.hibernate.boot.model.naming.PhysicalNamingStrategySnakeCaseImpl;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;

/** All PostgreSQL entity mappings, isolated from Spring configuration and external services. */
public class EntityRelationshipSchemaTests {
    public static Configuration configuration(String database) throws Exception {
        var scan = new ClassPathScanningCandidateComponentProvider(false);
        scan.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
        var cfg = new Configuration();
        for (var candidate : scan.findCandidateComponents("fit.se.smartdormitorymanagementsystemserver.models")) {
            cfg.addAnnotatedClass(Class.forName(candidate.getBeanClassName()));
        }
        cfg.setPhysicalNamingStrategy(new PhysicalNamingStrategySnakeCaseImpl());
        cfg.setProperty("hibernate.connection.driver_class", "org.h2.Driver");
        cfg.setProperty("hibernate.connection.url", "jdbc:h2:mem:" + database + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        cfg.setProperty("hibernate.connection.username", "sa");
        cfg.setProperty("hibernate.connection.password", "");
        cfg.setProperty("hibernate.hbm2ddl.auto", "create-drop");
        cfg.setProperty("hibernate.hbm2ddl.halt_on_error", "true");
        cfg.setProperty("hibernate.generate_statistics", "true");
        return cfg;
    }

    @Test
    void columnsKeysAndIndexesMatchTheReviewedSchemaBaseline() throws Exception {
        try (SessionFactory factory = configuration("relationship_schema").buildSessionFactory();
                var session = factory.openSession()) {
            String actual = session.doReturningWork(connection -> {
                DatabaseMetaData metadata = connection.getMetaData();
                var lines = new TreeSet<String>();
                var tables = new ArrayList<String>();
                try (var rs = metadata.getTables(null, "PUBLIC", "%", new String[] {"TABLE"})) {
                    while (rs.next()) tables.add(rs.getString("TABLE_NAME"));
                }
                for (String table : tables) {
                    try (var rs = metadata.getColumns(null, "PUBLIC", table, "%")) {
                        while (rs.next()) lines.add("COLUMN|" + table + "|" + rs.getString("COLUMN_NAME") + "|"
                                + rs.getInt("DATA_TYPE") + "|" + rs.getInt("COLUMN_SIZE") + "|"
                                + rs.getInt("DECIMAL_DIGITS") + "|" + rs.getInt("NULLABLE"));
                    }
                    try (var rs = metadata.getPrimaryKeys(null, "PUBLIC", table)) {
                        while (rs.next()) lines.add("PK|" + table + "|" + rs.getString("COLUMN_NAME"));
                    }
                    try (var rs = metadata.getImportedKeys(null, "PUBLIC", table)) {
                        while (rs.next()) lines.add("FK|" + table + "|" + rs.getString("FKCOLUMN_NAME")
                                + "|" + rs.getString("PKTABLE_NAME") + "|" + rs.getString("PKCOLUMN_NAME"));
                    }
                    var indexes = new java.util.TreeMap<String, String>();
                    try (var rs = metadata.getIndexInfo(null, "PUBLIC", table, false, false)) {
                        while (rs.next()) {
                            String column = rs.getString("COLUMN_NAME");
                            if (column == null) continue;
                            String key = rs.getString("INDEX_NAME");
                            indexes.merge(key, "|" + column + ":" + rs.getBoolean("NON_UNIQUE"), String::concat);
                        }
                    }
                    indexes.values().forEach(columns -> lines.add("INDEX|" + table + columns));
                }
                return String.join("\n", lines) + "\n";
            });
            Path baseline = Path.of("src/test/resources/entity-relationships-schema.txt");
            var expected = new TreeSet<>(Files.readAllLines(baseline));
            var observed = new TreeSet<>(actual.lines().toList());
            var removed = new TreeSet<>(expected);
            removed.removeAll(observed);
            var added = new TreeSet<>(observed);
            added.removeAll(expected);
            if (!removed.isEmpty() || !added.isEmpty()) {
                // Written for review only; the baseline is updated by hand after checking every line.
                Files.writeString(Path.of("target/entity-relationships-schema.actual.txt"), actual);
            }
            assertTrue(removed.isEmpty() && added.isEmpty(), () -> "Removed: " + removed + "\nAdded: " + added);
        }
    }

    /** Relational design rule of the project: no table stands alone, and all tables form one connected graph. */
    @Test
    void everyTableIsConnectedByForeignKeys() throws Exception {
        try (SessionFactory factory = configuration("relationship_graph").buildSessionFactory();
                var session = factory.openSession()) {
            var graph = session.doReturningWork(connection -> {
                try {
                    return ForeignKeyGraph.read(connection, "PUBLIC");
                } catch (Exception error) {
                    throw new IllegalStateException(error);
                }
            });
            assertEquals(70, graph.tables().size(), "All PostgreSQL tables of the application");
            assertEquals(java.util.Set.of(), graph.tablesWithoutForeignKeys(), "Every table must have a foreign key");
            assertEquals(1, graph.components().size(), () -> "Disconnected groups: " + graph.components());
        }
    }
}
