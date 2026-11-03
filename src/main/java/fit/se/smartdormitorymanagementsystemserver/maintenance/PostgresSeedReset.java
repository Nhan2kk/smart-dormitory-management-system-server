package fit.se.smartdormitorymanagementsystemserver.maintenance;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.JoinTable;
import jakarta.persistence.Table;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

/** Explicit maintenance command. Never invoked by application startup. Resets PostgreSQL only. */
public final class PostgresSeedReset {
    private PostgresSeedReset() {}
    private static final List<String> SEEDS = List.of("seed.sql", "seed_facilities.sql", "seed_relationship_defaults.sql");

    public static void main(String[] args) throws Exception {
        String url = required("RESET_DB_URL"), user = required("RESET_DB_USERNAME");
        String password = System.getenv().getOrDefault("RESET_DB_PASSWORD", "");
        if (!url.startsWith("jdbc:postgresql://")) throw new IllegalArgumentException("Use an explicit PostgreSQL JDBC URL");
        URI uri = URI.create(url.substring(5));
        if (uri.getUserInfo() != null || (uri.getQuery() != null && uri.getQuery().matches("(?i).*(password|user)=.*"))) {
            throw new IllegalArgumentException("Keep credentials in RESET_DB_USERNAME/RESET_DB_PASSWORD, not the URL");
        }
        String target = uri.getHost() + ":" + (uri.getPort() < 0 ? 5432 : uri.getPort()) + uri.getPath();
        if (!java.util.Set.of("127.0.0.1", "localhost", "::1").contains(uri.getHost())) {
            String account = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(user.getBytes(StandardCharsets.UTF_8))).substring(0, 12);
            target += "#account-" + account;
        }
        boolean apply = List.of(args).contains("--apply");
        if (apply && !List.of(args).contains("--confirm-target=" + target)) {
            throw new IllegalArgumentException("Reset requires --confirm-target=" + target);
        }
        var dataSource = new DriverManagerDataSource(url, user, password);
        if (!apply) {
            var properties = new java.util.Properties();
            properties.setProperty("options", "-c default_transaction_read_only=on -c statement_timeout=15000");
            dataSource.setConnectionProperties(properties);
        }
        Path ddl = Path.of("target/reset/generated-schema.sql").toAbsolutePath();
        Files.createDirectories(ddl.getParent());
        Files.deleteIfExists(ddl);
        var factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(dataSource);
        factory.setPackagesToScan("fit.se.smartdormitorymanagementsystemserver.models");
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of(
                "hibernate.hbm2ddl.auto", "none",
                "jakarta.persistence.schema-generation.database.action", "none",
                "jakarta.persistence.schema-generation.scripts.action", "create",
                "jakarta.persistence.schema-generation.scripts.create-target", ddl.toString(),
                "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy"));
        TreeSet<String> tables = new TreeSet<>();
        try {
            factory.afterPropertiesSet();
            for (var entity : factory.getObject().getMetamodel().getEntities()) {
                Class<?> type = entity.getJavaType();
                tables.add(type.getAnnotation(Table.class).name());
                for (var field : type.getDeclaredFields()) {
                    if (field.isAnnotationPresent(CollectionTable.class)) tables.add(field.getAnnotation(CollectionTable.class).name());
                    if (field.isAnnotationPresent(JoinTable.class)) tables.add(field.getAnnotation(JoinTable.class).name());
                }
            }
        } finally { factory.destroy(); }
        if (tables.stream().anyMatch(name -> !name.matches("[a-z_]+"))) throw new IllegalStateException("Unexpected table identifier");
        String phase = "preflight";
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                var unknown = new ArrayList<String>();
                try (var statement = connection.createStatement(); var result = statement.executeQuery(
                        "select tablename from pg_tables where schemaname='public' order by tablename")) {
                    while (result.next()) if (!tables.contains(result.getString(1))) unknown.add(result.getString(1));
                }
                if (!unknown.isEmpty()) throw new IllegalStateException("Unmapped public tables detected; reset refused: " + unknown);
                try (var statement = connection.createStatement(); var result = statement.executeQuery("""
                        select (select count(*) from pg_class c join pg_namespace n on n.oid=c.relnamespace where n.nspname='public' and c.relrowsecurity),
                               (select count(*) from pg_trigger t join pg_class c on c.oid=t.tgrelid join pg_namespace n on n.oid=c.relnamespace where n.nspname='public' and not t.tgisinternal)
                        """)) {
                    result.next();
                    if (result.getLong(1) != 0 || result.getLong(2) != 0) {
                        throw new IllegalStateException("RLS/custom triggers detected; review and preserve security objects before reset");
                    }
                }
                System.out.println("Target: " + target + "; mapped tables: " + tables.size() + "; seeds: " + SEEDS);
                if (!apply) {
                    System.out.println("DRY RUN: no schema or data changed. Stop the application and back up before applying.");
                    connection.rollback(); return;
                }
                phase = "drop application tables";
                // One DROP handles cycles inside the known application set; no CASCADE into other schemas.
                execute(connection, "DROP TABLE IF EXISTS " + tables.stream().map(name -> "public.\"" + name + "\"").reduce((a,b) -> a + "," + b).orElseThrow());
                execute(connection, "DROP SEQUENCE IF EXISTS public.employee_code_seq");
                phase = "create schema";
                execute(connection, Files.readString(ddl));
                for (String migration : List.of("2026_10_31_employee_management.sql", "2026_11_03_request_processors.sql", "2026_11_03_location_snapshot_fks.sql")) {
                    phase = migration;
                    String sql = resource("database/migrations/" + migration).replaceAll("(?m)^(BEGIN|COMMIT);\\s*$", "");
                    execute(connection, sql);
                }
                for (String seed : SEEDS) { phase = seed; execute(connection, resource("database/" + seed)); }
                phase = "verify seed";
                try (var statement = connection.createStatement(); var result = statement.executeQuery(
                        "select (select count(*) from students), (select count(*) from student_emergency_contacts), (select count(*) from rooms), (select count(*) from registrations), (select count(*) from iot_devices)")) {
                    result.next();
                    if (result.getLong(1) != 210 || result.getLong(2) != 420 || result.getLong(3) != 30 || result.getLong(4) != 0 || result.getLong(5) != 30) {
                        throw new IllegalStateException("Unexpected seed counts; entire reset rolled back");
                    }
                    System.out.println("Verified: 210 students, 420 contacts, 30 rooms, 30 IoT devices, 0 registrations.");
                }
                try (var statement = connection.createStatement(); var result = statement.executeQuery("""
                        select (select count(*) from students where status <> 'ACTIVE' or building is not null
                                or floor is not null or room_number is not null or bed_number is not null
                                or start_date is not null or end_date is not null),
                               (select count(*) from beds where student_id is not null or status in ('OCCUPIED','RESERVED')),
                               (select count(*) from rooms where status='ACTIVE')
                        """)) {
                    result.next();
                    if (result.getLong(1) != 0 || result.getLong(2) != 0 || result.getLong(3) != 0) {
                        throw new IllegalStateException("Seed must start without student residency; entire reset rolled back");
                    }
                    System.out.println("Verified: all students not registered, no assigned/reserved beds, maintenance retained.");
                }
                connection.commit();
                System.out.println("RESET COMMITTED. PostgreSQL application tables recreated and default seeds loaded.");
            } catch (Exception failure) {
                connection.rollback();
                if (failure instanceof SQLException sql) {
                    throw new IllegalStateException("Reset rolled back during " + phase + "; SQLState=" + sql.getSQLState() + "; " + sql.getMessage());
                }
                throw failure;
            }
        }
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing " + name);
        return value;
    }

    private static String resource(String name) throws java.io.IOException {
        return new ClassPathResource(name).getContentAsString(StandardCharsets.UTF_8);
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (var statement = connection.createStatement()) { statement.execute(sql); }
    }
}
