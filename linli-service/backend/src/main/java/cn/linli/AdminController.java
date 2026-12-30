package cn.linli;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1/admin")
class AdminController {
    private final Db db;
    private final PasswordEncoder passwords;

    AdminController(Db db, PasswordEncoder passwords) {
        this.db = db;
        this.passwords = passwords;
    }

    private static final String USERS =
            """
select u.id,u.username,u.name,u.phone,u.status,u.version,u.house_id,u.review_note,u.created_at,
r.code as role,b.name as building_name,h.room_no
from sys_user u join sys_role r on r.id=u.role_id left join house h on h.id=u.house_id
left join building b on b.id=h.building_id where 1=1
""";

    @GetMapping("/roles")
    Api roles() {
        User.require("ADMIN");
        return Api.ok(db.list("select * from sys_role order by id"));
    }

    @GetMapping("/users")
    Api users(@RequestParam Map<String, String> q) {
        User.require("ADMIN");
        Page p =
                db.query(USERS)
                        .eq(q, "status", "u.status")
                        .eq(q, "role", "r.code")
                        .search(q, "concat(u.name,' ',u.username)")
                        .page(q, "u.id desc");
        p.records().forEach(r -> r.mask("phone"));
        return Api.ok(p);
    }

    @GetMapping("/users/{id}")
    Api user(@PathVariable long id) {
        User.require("ADMIN");
        return Api.ok(db.one(USERS + " and u.id=?", id));
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Api add(@RequestBody Input in) {
        User a = User.require("ADMIN");
        String role = in.choice("role", "STAFF", "ADMIN");
        long id =
                db.insert(
                        """
insert into sys_user(username,name,phone,role_id,password_hash,status,must_change_password)
values(?,?,?,?,?,'ACTIVE',true)
""",
                        in.username(),
                        in.text("name", 40),
                        in.phone("phone"),
                        role.equals("STAFF") ? 2 : 3,
                        passwords.encode(in.password("password")));
        db.event(a.id(), a.role(), "ACCOUNT", id, "CREATE", null, "ACTIVE", role);
        return user(id);
    }

    @PatchMapping("/users/{id}")
    @Transactional
    Api edit(@PathVariable long id, @RequestBody Input in) {
        User a = User.require("ADMIN");
        var old = db.lock("sys_user", id);
        in.version(old);
        if (in.containsKey("role") || in.containsKey("password")) throw Problem.invalid("role");
        Long house = null;
        if (old.num("roleId") == 1) {
            house = in.id("houseId");
            AuthController.checkHouse(db, house);
        }
        db.exec(
                "update sys_user set name=?,phone=?,house_id=?,version=version+1 where id=?",
                in.text("name", 40),
                in.phone("phone"),
                house,
                id);
        db.event(a.id(), a.role(), "ACCOUNT", id, "EDIT", null, null, null);
        return user(id);
    }

    @PostMapping("/users/{id}/{action}")
    @Transactional
    Api action(@PathVariable long id, @PathVariable String action, @RequestBody Input in) {
        User a = User.require("ADMIN");
        if (id == a.id()) throw Problem.denied();
        db.lock("sys_role", 3);
        var actor = db.lock("sys_user", a.id());
        if (actor.num("roleId") != 3
                || !"ACTIVE".equals(actor.str("status"))
                || actor.num("sessionVersion") != a.sessionVersion()) throw Problem.denied();
        var row = db.lock("sys_user", id);
        in.version(row);
        String old = row.str("status"), next = old, note = null;
        long role = row.num("roleId");
        switch (action) {
            case "review" -> {
                row.status("PENDING", "REJECTED");
                if (role != 1) throw Problem.denied();
                if (in.choice("decision", "APPROVE", "REJECT").equals("APPROVE")) next = "ACTIVE";
                else {
                    next = "REJECTED";
                    note = in.text("note", 500);
                }
            }
            case "disable" -> {
                row.status("ACTIVE");
                next = "DISABLED";
                note = in.text("reason", 500);
            }
            case "enable" -> {
                row.status("DISABLED");
                next = "ACTIVE";
            }
            case "role" -> {
                if (role == 1) throw Problem.denied();
                note = in.choice("role", "STAFF", "ADMIN");
                role = note.equals("STAFF") ? 2 : 3;
            }
            default -> throw Problem.missing();
        }
        if ("ACTIVE".equals(next) && role == 1) AuthController.checkHouse(db, row.num("houseId"));
        db.exec(
                "update sys_user set"
                    + " status=?,review_note=?,role_id=?,session_version=session_version+1,version=version+1"
                    + " where id=?",
                next,
                note,
                role,
                id);
        if ("PENDING".equals(old) && "ACTIVE".equals(next))
            db.exec("update recovery_device set session_version=session_version+1 where user_id=? and session_version=?", id, row.num("sessionVersion"));
        db.event(a.id(), a.role(), "ACCOUNT", id, action.toUpperCase(Locale.ROOT), old, next, note);
        return user(id);
    }

    @GetMapping("/events")
    Api events(@RequestParam Map<String, String> q) {
        User.require("ADMIN");
        return Api.ok(
                db.query(
                                """
select e.*,u.name as actor_name from operation_event e join sys_user u on e.actor_id=u.id
where target_type in ('ACCOUNT','BUILDING','HOUSE','DICTIONARY','FACILITY')
""")
                        .eq(q, "targetType", "target_type")
                        .eq(q, "targetId", "target_id")
                        .dates(q, "e.created_at")
                        .page(q, "e.id desc"));
    }
}
