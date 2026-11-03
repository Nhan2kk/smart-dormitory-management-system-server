import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/** Read-only P0 audit. Uses JDBC directly, never starts Spring, migrations or seed initializers. */
class EntityRelationPreflight {
    public static void main(String[] args) throws Exception {
        Map<String, String> config = new LinkedHashMap<>();
        Path env = Path.of(args.length > 0 ? args[0] : ".env");
        if (Files.exists(env)) {
            for (String line : Files.readAllLines(env)) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#") || !line.contains("=")) continue;
                int split = line.indexOf('=');
                String value = line.substring(split + 1).trim();
                if (value.length() >= 2 && ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'")))) value = value.substring(1, value.length() - 1);
                config.put(line.substring(0, split).trim(), value);
            }
        }
        for (String key : new String[]{"DB_URL", "DB_USERNAME", "DB_PASSWORD"}) {
            if (System.getenv(key) != null) config.put(key, System.getenv(key));
            if (!config.containsKey(key)) throw new IllegalArgumentException("Missing " + key);
        }
        Properties properties = new Properties();
        properties.setProperty("user", config.get("DB_USERNAME"));
        properties.setProperty("password", config.get("DB_PASSWORD"));
        properties.setProperty("options", "-c default_transaction_read_only=on -c statement_timeout=15000");
        properties.setProperty("connectTimeout", "15");
        properties.setProperty("socketTimeout", "20");
        Map<String, Long> checks = new LinkedHashMap<>();
        checks.put("room_floor_building_mismatch", 0L);
        String[] dependents = {"room_utility_report", "room_utility_violation", "room_utility_discipline_proposal"};
        try (Connection connection = DriverManager.getConnection(config.get("DB_URL"), properties)) {
            connection.setReadOnly(true);
            connection.setAutoCommit(false);
            checks.put("room_floor_building_mismatch", count(connection,
                    "select count(*) from rooms r left join floors f on f.id=r.floor_id "
                    + "where f.id is null or r.building_id is distinct from f.building_id"));
            for (String table : dependents) {
                checks.put(table + "_bill_room_mismatch", count(connection,
                        "select count(*) from " + table + " r left join room_utility_bill b on b.id=r.bill_id "
                        + "where b.id is null or r.room_id is distinct from b.room_id"));
            }
            for (String[] location : new String[][]{
                    {"registrations", ""}, {"check_in_records", ""}, {"room_checkout_requests", ""},
                    {"room_transfer_requests", "current_"}, {"room_transfer_requests", "desired_"},
                    {"residency_records", ""}, {"residency_records", "old_"}}) {
                String table = location[0], prefix = location[1];
                checks.put(table + "_" + prefix + "bed_room_mismatch", count(connection,
                        "select count(*) from " + table + " r left join beds b on b.id=r." + prefix + "bed_id "
                        + "where r." + prefix + "room_id is distinct from b.room_id"));
            }
            checks.put("check_in_registration_owner_mismatch", count(connection,
                    "select count(*) from check_in_records c left join registrations r on r.id=c.registration_id "
                    + "where r.id is null or c.student_id is distinct from r.student_id"));
            for (String[] location : new String[][]{
                    {"registrations", ""}, {"room_checkout_requests", ""},
                    {"room_transfer_requests", "current_"}, {"room_transfer_requests", "desired_"},
                    {"residency_records", ""}, {"residency_records", "old_"}}) {
                String table = location[0], prefix = location[1];
                checks.put(table + "_" + prefix + "snapshot_reference_mismatch", count(connection,
                        "select count(*) from " + table + " r left join buildings b on b.id=r." + prefix + "building_id "
                        + "left join floors f on f.id=r." + prefix + "floor_id "
                        + "where (r." + prefix + "building_id is not null and b.id is null) "
                        + "or (r." + prefix + "floor_id is not null and f.id is null)"));
            }
            checks.put("iot_device_room_code_mismatch", count(connection,
                    "select count(*) from iot_devices d join rooms r on r.id=d.room_id "
                    + "where d.room_code is distinct from r.code"));
            checks.put("iot_incident_room_code_mismatch", count(connection,
                    "select count(*) from iot_incidents d join rooms r on r.id=d.room_id "
                    + "where d.room_code is distinct from r.code"));
            checks.put("compatibility_column_metadata_mismatch", count(connection,
                    "select count(*) from (values ('rooms','building_id'), ('room_utility_report','room_id'), "
                    + "('room_utility_violation','room_id'), ('room_utility_discipline_proposal','room_id')) "
                    + "expected(table_name,column_name) left join information_schema.columns c "
                    + "on c.table_schema='public' and c.table_name=expected.table_name and c.column_name=expected.column_name "
                    + "where c.column_name is null or c.data_type <> 'character varying' "
                    + "or c.character_maximum_length <> 36 or c.is_nullable <> 'NO'"));
            checks.put("snapshot_column_metadata_mismatch", count(connection,
                    "select count(*) from (values "
                    + "('registrations','building_id','NO'),('registrations','floor_id','NO'),('registrations','room_id','NO'),"
                    + "('check_in_records','student_id','NO'),('check_in_records','room_id','NO'),"
                    + "('room_checkout_requests','building_id','NO'),('room_checkout_requests','floor_id','YES'),('room_checkout_requests','room_id','NO'),"
                    + "('room_transfer_requests','current_building_id','YES'),('room_transfer_requests','current_floor_id','YES'),('room_transfer_requests','current_room_id','YES'),"
                    + "('room_transfer_requests','desired_building_id','NO'),('room_transfer_requests','desired_floor_id','YES'),('room_transfer_requests','desired_room_id','NO'),"
                    + "('residency_records','building_id','YES'),('residency_records','floor_id','YES'),('residency_records','room_id','YES'),"
                    + "('residency_records','old_building_id','YES'),('residency_records','old_floor_id','YES'),('residency_records','old_room_id','YES')) "
                    + "expected(table_name,column_name,nullable) left join information_schema.columns c "
                    + "on c.table_schema='public' and c.table_name=expected.table_name and c.column_name=expected.column_name "
                    + "where c.column_name is null or c.data_type <> 'character varying' "
                    + "or c.character_maximum_length <> 36 or c.is_nullable <> expected.nullable"));
            for (String table : new String[]{"rooms", "floors", "room_utility_bill",
                    "room_utility_report", "room_utility_violation", "room_utility_discipline_proposal",
                    "registrations", "check_in_records", "room_transfer_requests", "room_checkout_requests", "residency_records"}) {
                checks.put(table + "_rows", count(connection, "select count(*) from " + table));
            }
            checks.put("public_foreign_keys", count(connection,
                    "select count(*) from pg_constraint c join pg_namespace n on n.oid=c.connamespace "
                    + "where c.contype='f' and n.nspname='public'"));
            connection.rollback();
        } catch (java.sql.SQLException failure) {
            // Do not print JDBC URL, credentials, row contents, or driver exception details.
            throw new IllegalStateException("Read-only preflight failed; SQLState=" + failure.getSQLState());
        }
        boolean passed = checks.entrySet().stream().filter(e -> e.getKey().endsWith("mismatch"))
                .allMatch(e -> e.getValue() == 0);
        StringBuilder json = new StringBuilder("{\n  \"checkedAt\": \"").append(Instant.now())
                .append("\",\n  \"readOnly\": true,\n  \"passed\": ").append(passed).append(",\n  \"checks\": {");
        int index = 0;
        for (var entry : checks.entrySet()) {
            if (index++ > 0) json.append(',');
            json.append("\n    \"").append(entry.getKey()).append("\": ").append(entry.getValue());
        }
        json.append("\n  }\n}\n");
        Path output = Path.of("target/entity-refactor/preflight.json");
        Files.createDirectories(output.getParent());
        Files.writeString(output, json);
        System.out.print(json);
        if (!passed) throw new IllegalStateException("Entity refactor blocked by data mismatches; no data was changed");
    }

    private static long count(Connection connection, String sql) throws java.sql.SQLException {
        try (var statement = connection.createStatement()) {
            statement.setQueryTimeout(15);
            try (var result = statement.executeQuery(sql)) { result.next(); return result.getLong(1); }
        }
    }
}
