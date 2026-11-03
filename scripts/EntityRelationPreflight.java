import java.nio.file.*;
import java.sql.*;
import java.util.*;

/** Read-only preflight for the clean PostgreSQL schema. Never starts the application. */
class EntityRelationPreflight {
    public static void main(String[] args) throws Exception {
        Map<String,String> config = new HashMap<>();
        Path env = Path.of(args.length > 0 ? args[0] : ".env");
        if (Files.exists(env)) for (String line : Files.readAllLines(env)) {
            if (line.trim().startsWith("#") || !line.contains("=")) continue;
            int split=line.indexOf('='); String value=line.substring(split+1).trim();
            if (value.length()>1 && ((value.startsWith("\"") && value.endsWith("\"")) || (value.startsWith("'") && value.endsWith("'")))) value=value.substring(1,value.length()-1);
            config.put(line.substring(0,split).trim(),value);
        }
        for (String name : List.of("DB_URL","DB_USERNAME","DB_PASSWORD")) {
            if (System.getenv(name)!=null) config.put(name,System.getenv(name));
            if (!config.containsKey(name)) throw new IllegalArgumentException("Missing " + name);
        }
        Properties properties=new Properties(); properties.setProperty("user",config.get("DB_USERNAME")); properties.setProperty("password",config.get("DB_PASSWORD"));
        properties.setProperty("options","-c default_transaction_read_only=on -c statement_timeout=15000");
        try (Connection c=DriverManager.getConnection(config.get("DB_URL"),properties)) {
            c.setAutoCommit(false); c.setReadOnly(true);
            for (String table : List.of("users","students","student_emergency_contacts","employees","buildings","floors","rooms","beds","registrations","check_in_records","room_transfer_requests","room_checkout_requests","residency_records")) {
                try (Statement s=c.createStatement(); ResultSet r=s.executeQuery("select count(*) from public."+table)) {r.next();System.out.println(table+"_rows="+r.getLong(1));}
            }
            try (Statement s=c.createStatement();ResultSet r=s.executeQuery("select count(*) from pg_constraint where contype='f' and connamespace='public'::regnamespace")) {r.next();System.out.println("public_foreign_keys="+r.getLong(1));}
            c.rollback(); System.out.println("READ ONLY: use entity-relation-release-check.sql for column/FK validation.");
        } catch(SQLException failure) {throw new IllegalStateException("Read-only preflight failed; SQLState="+failure.getSQLState());}
    }
}
