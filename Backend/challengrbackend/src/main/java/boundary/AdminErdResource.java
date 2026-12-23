package boundary;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Datenbank-Schema fürs Dashboard (Seite /erd): alle Tabellen der JPA-Entitäten (keine Keycloak-Tabellen),
 * Spalten, Primärschlüssel, Zeilenzahl und Beziehungen. Beziehungen sind echte Fremdschlüssel oder
 * „logisch“ (nur eine ID-Spalte ohne Fremdschlüssel, erkannt am Spaltennamen, siehe {@link #LOGICAL}).
 * Die Tabellen-Vorschau zeigt höchstens 200 Zeilen, Binärdaten und Push-Tokens maskiert.
 */
@Path("/api/admin/erd")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed("admin") // nur Admins (Keycloak-Realm-Rolle "admin"), Dashboard schickt das Token
public class AdminErdResource {

    @Inject
    DataSource dataSource;

    @Inject
    EntityManager em;

    public record ErdResponse(String catalog, String schema, List<Table> tables, List<Relation> relations) {
    }

    public record Table(String name, List<Column> columns, List<String> primaryKey, long rowCount) {
    }

    public record Column(String name, String type, boolean nullable) {
    }

    public record Relation(String fromTable, List<String> fromColumns, String toTable, List<String> toColumns,
                           String name, boolean logical) {
    }

    public record TableDataResponse(String table, List<String> columns, List<Map<String, Object>> rows) {
    }

    /** Spalte ohne Fremdschlüssel → Zieltabelle.Spalte (gilt in jeder Tabelle, in der die Spalte vorkommt). */
    static final Map<String, String> LOGICAL = Map.ofEntries(
            Map.entry("player_id", "player.id"),
            Map.entry("from_player_id", "player.id"),
            Map.entry("to_player_id", "player.id"),
            Map.entry("player_a_id", "player.id"),
            Map.entry("player_b_id", "player.id"),
            Map.entry("winner_id", "player.id"),
            Map.entry("blockerid", "player.id"),
            Map.entry("blockedid", "player.id"),
            Map.entry("reporterid", "player.id"),
            Map.entry("reportedid", "player.id"),
            Map.entry("battle_id", "battle.id"),
            Map.entry("challenge_id", "challenges.id"),
            Map.entry("category_id", "challenge_categories.id"),
            Map.entry("item_id", "shop_item.id"),
            Map.entry("story_id", "roadmap_story.id"),
            Map.entry("tile_key", "landmark_tile.tile_key")
    );

    /** Spalten, deren Inhalt die Vorschau nicht zeigt. */
    private static final Set<String> MASKED = Set.of("token", "password", "secret");

    @GET
    public Response getErd() {
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String catalog = conn.getCatalog();
            String schema = safeSchema(conn);
            Map<String, String> actual = actualTableNames(meta, catalog, schema);

            Map<String, Table> tables = new LinkedHashMap<>();
            for (Map.Entry<String, String> t : actual.entrySet()) {
                List<Column> cols = new ArrayList<>();
                try (ResultSet rs = meta.getColumns(catalog, schema, t.getValue(), "%")) {
                    while (rs.next()) {
                        cols.add(new Column(lower(rs.getString("COLUMN_NAME")), rs.getString("TYPE_NAME"),
                                rs.getInt("NULLABLE") != DatabaseMetaData.columnNoNulls));
                    }
                }
                Map<Short, String> pk = new TreeMap<>();
                try (ResultSet rs = meta.getPrimaryKeys(catalog, schema, t.getValue())) {
                    while (rs.next()) pk.put(rs.getShort("KEY_SEQ"), lower(rs.getString("COLUMN_NAME")));
                }
                tables.put(t.getKey(), new Table(t.getKey(), cols, new ArrayList<>(pk.values()),
                        count(conn, meta, schema, t.getValue())));
            }

            List<Relation> relations = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (Map.Entry<String, String> t : actual.entrySet()) {
                // Fremdschlüssel nach Name gruppieren (zusammengesetzte Schlüssel)
                Map<String, TreeMap<Short, String[]>> byName = new LinkedHashMap<>();
                Map<String, String> target = new LinkedHashMap<>();
                try (ResultSet fk = meta.getImportedKeys(catalog, schema, t.getValue())) {
                    while (fk.next()) {
                        String to = lower(fk.getString("PKTABLE_NAME"));
                        if (!tables.containsKey(to)) continue;
                        String name = fk.getString("FK_NAME");
                        if (name == null || name.isBlank()) name = t.getKey() + "->" + to;
                        target.put(name, to);
                        byName.computeIfAbsent(name, k -> new TreeMap<>()).put(fk.getShort("KEY_SEQ"),
                                new String[]{lower(fk.getString("FKCOLUMN_NAME")), lower(fk.getString("PKCOLUMN_NAME"))});
                    }
                }
                for (Map.Entry<String, TreeMap<Short, String[]>> e : byName.entrySet()) {
                    List<String> from = e.getValue().values().stream().map(c -> c[0]).toList();
                    List<String> to = e.getValue().values().stream().map(c -> c[1]).toList();
                    if (seen.add(relKey(t.getKey(), from))) {
                        relations.add(new Relation(t.getKey(), from, target.get(e.getKey()), to, e.getKey(), false));
                    }
                }
            }

            for (Table t : tables.values()) {
                for (Column c : t.columns()) {
                    String ref = LOGICAL.get(c.name());
                    if (ref == null) continue;
                    String toTable = ref.substring(0, ref.indexOf('.'));
                    String toCol = ref.substring(ref.indexOf('.') + 1);
                    if (toTable.equals(t.name()) || !tables.containsKey(toTable)) continue;
                    if (!seen.add(relKey(t.name(), List.of(c.name())))) continue;
                    relations.add(new Relation(t.name(), List.of(c.name()), toTable, List.of(toCol), c.name(), true));
                }
            }

            return Response.ok(new ErdResponse(catalog, schema, new ArrayList<>(tables.values()), relations)).build();
        } catch (Exception e) {
            return Response.status(500).entity(Map.of(
                    "error", "erd_introspection_failed",
                    "message", e.getMessage() == null ? e.getClass().getName() : e.getMessage()
            )).build();
        }
    }

    @GET
    @Path("/table/{table}")
    public Response getTableData(@PathParam("table") String table, @QueryParam("limit") Integer limit) {
        int safeLimit = (limit == null || limit <= 0) ? 50 : Math.min(limit, 200);
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String schema = safeSchema(conn);
            String actualTable = actualTableNames(meta, conn.getCatalog(), schema).get(lower(table));
            if (actualTable == null) {
                return Response.status(403).entity(Map.of("error", "table_not_allowed", "message", "Table is not available")).build();
            }

            String sql = "SELECT * FROM " + qualified(meta, schema, actualTable) + " LIMIT ?";
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setInt(1, safeLimit);
                try (ResultSet rs = stmt.executeQuery()) {
                    ResultSetMetaData rsMeta = rs.getMetaData();
                    List<String> columns = new ArrayList<>();
                    for (int i = 1; i <= rsMeta.getColumnCount(); i++) columns.add(lower(rsMeta.getColumnLabel(i)));

                    List<Map<String, Object>> rows = new ArrayList<>();
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        for (int i = 1; i <= columns.size(); i++) {
                            row.put(columns.get(i - 1), preview(columns.get(i - 1), rs.getObject(i)));
                        }
                        rows.add(row);
                    }
                    return Response.ok(new TableDataResponse(lower(actualTable), columns, rows)).build();
                }
            }
        } catch (Exception e) {
            return Response.status(500).entity(Map.of(
                    "error", "table_query_failed",
                    "message", e.getMessage() == null ? e.getClass().getName() : e.getMessage()
            )).build();
        }
    }

    static Object preview(String column, Object value) {
        if (value == null) return null;
        if (value instanceof byte[] b) return "[" + b.length + " Bytes]";
        if (MASKED.contains(column)) {
            String s = value.toString();
            return s.length() <= 4 ? "••••" : "••••" + s.substring(s.length() - 4);
        }
        return value instanceof Number || value instanceof Boolean ? value : value.toString();
    }

    /** Kleingeschriebener Tabellenname → Name, wie ihn die Datenbank führt; nur Tabellen unserer Entitäten. */
    private Map<String, String> actualTableNames(DatabaseMetaData meta, String catalog, String schema) throws Exception {
        Set<String> entityTables = new TreeSet<>();
        em.getMetamodel().getEntities().forEach(e -> entityTables.add(lower(tableNameFor(e.getJavaType()))));
        Map<String, String> out = new TreeMap<>();
        try (ResultSet rs = meta.getTables(catalog, schema, "%", new String[]{"TABLE"})) {
            while (rs.next()) {
                String name = rs.getString("TABLE_NAME");
                if (entityTables.contains(lower(name))) out.put(lower(name), name);
            }
        }
        return out;
    }

    private static long count(Connection conn, DatabaseMetaData meta, String schema, String table) {
        try (PreparedStatement st = conn.prepareStatement("SELECT COUNT(*) FROM " + qualified(meta, schema, table));
             ResultSet rs = st.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0;
        } catch (Exception e) {
            return -1;
        }
    }

    private static String tableNameFor(Class<?> entityClass) {
        jakarta.persistence.Table t = entityClass.getAnnotation(jakarta.persistence.Table.class);
        return (t != null && !t.name().isBlank()) ? t.name() : entityClass.getSimpleName();
    }

    private static String safeSchema(Connection conn) {
        try {
            String schema = conn.getSchema();
            return (schema != null && !schema.isBlank()) ? schema : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String qualified(DatabaseMetaData meta, String schema, String table) throws Exception {
        String q = meta.getIdentifierQuoteString();
        if (q == null || q.isBlank()) q = "\"";
        return (schema != null ? q + schema + q + "." : "") + q + table + q;
    }

    private static String relKey(String table, List<String> cols) {
        return table + "|" + String.join(",", cols);
    }

    private static String lower(String s) {
        return s == null ? null : s.toLowerCase(Locale.ROOT);
    }
}
