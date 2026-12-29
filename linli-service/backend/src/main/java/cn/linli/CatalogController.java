package cn.linli;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1/admin/{catalog:buildings|houses|dictionary}")
class CatalogController {
    private final Db db;

    CatalogController(Db db) {
        this.db = db;
    }

    String table(String catalog) {
        return switch (catalog) {
            case "houses" -> "house";
            case "buildings" -> "building";
            case "dictionary" -> "dict_entry";
            default -> throw Problem.missing();
        };
    }

    @GetMapping
    Api list(@PathVariable String catalog, @RequestParam Map<String, String> q) {
        User.require("ADMIN");
        var query =
                db.query(
                        catalog.equals("houses")
                                ? "select h.*,b.name as building_name from house h join building b"
                                      + " on b.id=h.building_id where 1=1"
                                : "select * from " + table(catalog) + " where 1=1");
        if (catalog.equals("houses")) query.eq(q, "buildingId", "building_id").search(q, "room_no");
        else query.search(q, "name");
        if (catalog.equals("dictionary")) query.eq(q, "groupCode", "group_code");
        return Api.ok(query.page(q, "1 desc"));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Api create(@PathVariable String catalog, @RequestBody Input in) {
        var a = User.require("ADMIN");
        long id;
        switch (catalog) {
            case "buildings" ->
                    id =
                            db.insert(
                                    "insert into building(code,name) values(?,?)",
                                    in.text("code", 32),
                                    in.text("name", 50));
            case "houses" -> {
                long parent = in.id("buildingId");
                if (!db.lock("building", parent).flag("enabled")) throw Problem.conflict();
                id =
                        db.insert(
                                "insert into house(building_id,room_no) values(?,?)",
                                parent,
                                in.text("roomNo", 32));
            }
            default ->
                    id =
                            db.insert(
                                    "insert into dict_entry(group_code,code,name,sort_no)"
                                        + " values(?,?,?,?)",
                                    in.choice("groupCode", "ITEM", "NOTICE", "REPAIR"),
                                    in.text("code", 32),
                                    in.text("name", 50),
                                    in.containsKey("sortNo") ? in.number("sortNo", 0, 9999) : 0);
        }
        db.event(a.id(), a.role(), type(catalog), id, "CREATE", null, "ACTIVE", null);
        return Api.ok(db.lock(table(catalog), id));
    }

    String type(String catalog) {
        return catalog.equals("dictionary")
                ? "DICTIONARY"
                : table(catalog).toUpperCase(Locale.ROOT);
    }

    @PatchMapping("/{id}")
    @Transactional
    Api update(@PathVariable String catalog, @PathVariable long id, @RequestBody Input in) {
        var a = User.require("ADMIN");
        String table = table(catalog);
        var r = db.lock(table, id);
        in.version(r);
        boolean enabled =
                in.containsKey("enabled")
                        ? "true".equals(in.choice("enabled", "true", "false"))
                        : r.flag("enabled");
        if (catalog.equals("houses")
                && enabled
                && !db.lock("building", r.num("buildingId")).flag("enabled"))
            throw Problem.conflict();
        if (!enabled
                && ((catalog.equals("houses")
                                && db.count(
                                                "select count(*) from sys_user where house_id=? and"
                                                    + " status in ('ACTIVE','PENDING')",
                                                id)
                                        > 0)
                        || (catalog.equals("buildings")
                                && db.count(
                                                "select count(*) from house where building_id=? and"
                                                    + " enabled=true",
                                                id)
                                        > 0))) throw new Problem(409, "IN_USE", "请先处理关联的住户或启用中的房屋");
        boolean room = catalog.equals("houses");
        String field = room ? "roomNo" : "name";
        String value = in.containsKey(field) ? in.text(field, room ? 32 : 50) : r.str(field);
        if (catalog.equals("dictionary") && in.containsKey("sortNo"))
            db.exec("update dict_entry set sort_no=? where id=?", in.number("sortNo", 0, 9999), id);
        db.exec(
                "update "
                        + table
                        + " set "
                        + (room ? "room_no" : "name")
                        + "=?,enabled=?,version=version+1 where id=?",
                value,
                enabled,
                id);
        db.event(
                a.id(),
                a.role(),
                type(catalog),
                id,
                "EDIT",
                r.flag("enabled") ? "ACTIVE" : "DISABLED",
                enabled ? "ACTIVE" : "DISABLED",
                null);
        return Api.ok(db.lock(table, id));
    }
}
