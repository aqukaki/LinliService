package cn.linli;

import org.springframework.jdbc.core.*;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;

import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;

class Row extends LinkedHashMap<String, Object> {
    String str(String k) {
        return Objects.toString(get(k), null);
    }

    long num(String k) {
        return Long.parseLong(str(k));
    }

    long id() {
        return num("id");
    }

    boolean flag(String k) {
        return Boolean.TRUE.equals(get(k)) || "1".equals(str(k));
    }

    void status(String... allowed) {
        if (!List.of(allowed).contains(str("status"))) throw Problem.conflict();
    }

    void owner(String field, long uid) {
        if (num(field) != uid) throw Problem.missing();
    }

    void mask(String field) {
        if (get(field) != null) put(field, str(field).replaceFirst("^(...).*?(....)$", "$1****$2"));
    }

    LocalDateTime time(String field) {
        return OffsetDateTime.parse(str(field)).toLocalDateTime();
    }
}

@Component
class Db {
    private final JdbcTemplate jdbc;
    private static final Pattern SNAKE = Pattern.compile("_([a-z])");

    private final org.springframework.context.ApplicationEventPublisher events;

    Db(JdbcTemplate jdbc, org.springframework.context.ApplicationEventPublisher events) {
        this.events = events;
        this.jdbc = jdbc;
    }

    private Row row(ResultSet rs, int i) throws SQLException {
        var r = new Row();
        var meta = rs.getMetaData();
        for (int j = 1; j <= meta.getColumnCount(); j++) {
            String key =
                    SNAKE.matcher(meta.getColumnLabel(j)).replaceAll(m -> m.group(1).toUpperCase());
            Object v = rs.getObject(j);
            if (v instanceof Timestamp t) v = t.toLocalDateTime();
            if (v instanceof LocalDateTime t)
                v = t.atZone(ZoneId.of("Asia/Shanghai")).toOffsetDateTime().toString();
            if (v != null && (key.equals("id") || key.endsWith("Id") || key.endsWith("By")))
                v = v.toString();
            r.put(key, v);
        }
        return r;
    }

    List<Row> list(String sql, Object... args) {
        return jdbc.query(sql, this::row, args);
    }

    Row find(String sql, Object... args) {
        var rows = list(sql, args);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    Row one(String sql, Object... args) {
        Row r = find(sql, args);
        if (r == null) throw Problem.missing();
        return r;
    }

    long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    int exec(String sql, Object... args) {
        return jdbc.update(sql, args);
    }

    long insert(String sql, Object... args) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(
                c -> {
                    var st = c.prepareStatement(sql, new String[] {"id"});
                    for (int i = 0; i < args.length; i++) st.setObject(i + 1, args[i]);
                    return st;
                },
                keys);
        return Objects.requireNonNull(keys.getKey()).longValue();
    }

    Row lock(String table, long id) {
        return one("select * from " + table + " where id=? for update", id);
    }

    void event(
            long actor,
            String role,
            String type,
            long id,
            String action,
            String from,
            String to,
            String note) {
        exec(
                "insert into"
                    + " operation_event(actor_id,actor_role,target_type,target_id,action,from_status,to_status,note,trace_id)"
                    + " values(?,?,?,?,?,?,?,?,?)",
                actor,
                role,
                type,
                id,
                action,
                from,
                to,
                note,
                Api.trace());
        events.publishEvent(new Change(type, id, action, to, actor, role));
    }

    List<Row> history(String type, long id, boolean staff) {
        return list(
                "select action,actor_role,created_at as event_time,from_status,to_status,note"
                        + (staff ? ",actor_id" : "")
                        + " from operation_event where target_type=? and target_id=? order by"
                        + " created_at,id",
                type,
                id);
    }

    String category(Input in, String group) {
        Row r = lock("dict_entry", in.id("categoryId"));
        if (!r.flag("enabled") || !group.equals(r.str("groupCode")))
            throw Problem.invalid("categoryId");
        return r.str("name");
    }

    Query query(String sql, Object... args) {
        return new Query(sql, args);
    }

    class Query {
        String sql;
        List<Object> args = new ArrayList<>();

        Query(String base, Object... values) {
            sql = base;
            args.addAll(Arrays.asList(values));
        }

        Query and(String clause, Object... values) {
            sql += " and " + clause;
            args.addAll(Arrays.asList(values));
            return this;
        }

        Query eq(Map<String, String> q, String field, String col) {
            if (!q.getOrDefault(field, "").isBlank()) and(col + "=?", q.get(field));
            return this;
        }

        Query dates(Map<String, String> q, String col) {
            if (q.containsKey("from"))
                and(col + ">=?", LocalDate.parse(q.get("from")).atStartOfDay());
            if (q.containsKey("to"))
                and(col + "<?", LocalDate.parse(q.get("to")).plusDays(1).atStartOfDay());
            return this;
        }

        Query search(Map<String, String> q, String column) {
            if (!q.getOrDefault("keyword", "").isBlank())
                and(column + " like ?", "%" + q.get("keyword").strip() + "%");
            return this;
        }

        Page page(Map<String, String> q, String sort) {
            int page = Integer.parseInt(q.getOrDefault("page", "1")),
                    size = Integer.parseInt(q.getOrDefault("size", "10"));
            if (page < 1 || size < 1 || size > 50) throw Problem.invalid("page");
            long total = count("select count(*) from (" + sql + ") filtered", args.toArray());
            args.add(size);
            args.add((page - 1L) * size);
            return new Page(
                    list(sql + " order by " + sort + " limit ? offset ?", args.toArray()),
                    page,
                    size,
                    total);
        }
    }
}

record Page(List<Row> records, int page, int size, long total) {}
