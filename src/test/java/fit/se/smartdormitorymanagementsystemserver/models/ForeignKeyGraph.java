package fit.se.smartdormitorymanagementsystemserver.models;

import java.sql.Connection;
import java.util.*;

/** Foreign keys of one database schema as an undirected table graph (works for H2 and PostgreSQL). */
record ForeignKeyGraph(Set<String> tables, Set<List<String>> edges) {

    static ForeignKeyGraph read(Connection connection, String schema) throws Exception {
        var metadata = connection.getMetaData();
        var tables = new TreeSet<String>();
        try (var rows = metadata.getTables(connection.getCatalog(), schema, "%", new String[] {"TABLE"})) {
            while (rows.next()) tables.add(rows.getString("TABLE_NAME").toLowerCase(Locale.ROOT));
        }
        var edges = new LinkedHashSet<List<String>>();
        for (String table : tables) {
            String stored = metadata.storesUpperCaseIdentifiers() ? table.toUpperCase(Locale.ROOT) : table;
            try (var rows = metadata.getImportedKeys(connection.getCatalog(), schema, stored)) {
                while (rows.next()) {
                    edges.add(List.of(table, rows.getString("PKTABLE_NAME").toLowerCase(Locale.ROOT), rows.getString("FK_NAME")));
                }
            }
        }
        return new ForeignKeyGraph(tables, edges);
    }

    /** Tables that neither reference another table nor are referenced by one. */
    Set<String> tablesWithoutForeignKeys() {
        var isolated = new TreeSet<>(tables);
        edges.forEach(edge -> edge.forEach(isolated::remove));
        return isolated;
    }

    /** Connected groups of tables when every foreign key is treated as a link in both directions. */
    List<Set<String>> components() {
        var parent = new HashMap<String, String>();
        tables.forEach(table -> parent.put(table, table));
        for (var edge : edges) parent.put(root(parent, edge.get(0)), root(parent, edge.get(1)));
        var groups = new TreeMap<String, Set<String>>();
        for (String table : tables) groups.computeIfAbsent(root(parent, table), key -> new TreeSet<>()).add(table);
        return new ArrayList<>(groups.values());
    }

    private static String root(Map<String, String> parent, String table) {
        String current = table;
        while (!parent.get(current).equals(current)) current = parent.get(current);
        return current;
    }
}
