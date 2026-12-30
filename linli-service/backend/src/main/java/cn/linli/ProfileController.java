package cn.linli;

import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;

@RestController
@RequestMapping("/api/v1")
class ProfileController extends Business {
    private final PasswordEncoder passwords;
    private final JdbcTemplate jdbc;

    ProfileController(Db db, Clock clock, PasswordEncoder passwords, JdbcTemplate jdbc) {
        super(db, clock);
        this.passwords = passwords;
        this.jdbc = jdbc;
    }

    @PostMapping("/me/username")
    @Transactional
    Api username(@RequestBody Input in) {
        long id = User.require("RESIDENT", "STAFF").id();
        Row user = db.lock("sys_user", id);
        in.version(user);
        if (!passwords.matches(in.password("password"), user.str("passwordHash")))
            throw new Problem(400, "PASSWORD", "当前密码不正确");
        String name = in.username();
        if (name.equals(user.str("username"))) throw Problem.invalid("username");
        db.exec("update sys_user set username=?,version=version+1 where id=?", name, id);
        event("ACCOUNT", id, "USERNAME", null, null, null);
        return Api.ok(name);
    }

    @PostMapping("/me/avatar")
    @Transactional
    Api upload(@RequestParam MultipartFile file) {
        long id = User.require("RESIDENT", "STAFF").id();
        byte[] image = PhotoController.normalize(file);
        db.lock("sys_user", id);
        db.exec("delete from profile_avatar where user_id=?", id);
        long avatar =
                db.insert("insert into profile_avatar(user_id,content) values(?,?)", id, image);
        return Api.ok(Long.toString(avatar));
    }

    @GetMapping("/avatars/{id}")
    ResponseEntity<byte[]> avatar(@PathVariable long id) {
        viewer();
        var data =
                jdbc.query(
                        "select a.content from profile_avatar a join sys_user u on u.id=a.user_id"
                            + " where a.id=? and u.status='ACTIVE'",
                        (rs, i) -> rs.getBytes(1),
                        id);
        if (data.isEmpty()) throw Problem.missing();
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.noStore())
                .body(data.getFirst());
    }

    @GetMapping("/me/name-request")
    Api mine() {
        return Api.ok(
                db.find(
                        "select id,requested_name,status,reason from name_request where user_id=?"
                            + " order by id desc limit 1",
                        User.require("RESIDENT", "STAFF").id()));
    }

    @PostMapping("/me/name-request")
    @Transactional
    Api request(@RequestBody Input in) {
        long id = User.require("RESIDENT", "STAFF").id();
        Row u = db.lock("sys_user", id);
        String name = in.text("name", 40);
        if (name.equals(u.str("name"))) throw Problem.invalid("name");
        if (db.count("select count(*) from name_request where status='PENDING' and user_id=?", id)
                > 0) throw Problem.conflict();
        db.exec(
                "insert into name_request(user_id,original_name,requested_name) values(?,?,?)",
                id,
                u.str("name"),
                name);
        db.exec(
                "insert into notification(recipient_id,category,summary,link) select"
                    + " u.id,'待办','姓名修改待审核','/a/users' from sys_user u join sys_role r on"
                    + " r.id=u.role_id where r.code='ADMIN' and u.status='ACTIVE'");
        event("ACCOUNT", id, "NAME_REQUEST", null, "PENDING", null);
        return mine();
    }

    @GetMapping("/admin/name-requests")
    Api pending() {
        User.require("ADMIN");
        return Api.ok(
                db.list(
                        "select n.id,n.user_id,n.original_name,n.requested_name,u.username,u.name"
                            + " from name_request n join sys_user u on u.id=n.user_id where"
                            + " n.status='PENDING' order by n.id"));
    }

    @PostMapping("/admin/name-requests/{id}")
    @Transactional
    Api review(@PathVariable long id, @RequestBody Input in) {
        long admin = User.require("ADMIN").id();
        Row request = db.lock("name_request", id);
        request.status("PENDING");
        long uid = request.num("userId");
        Row user = db.lock("sys_user", uid);
        boolean approve = in.choice("decision", "APPROVE", "REJECT").equals("APPROVE");
        String status = approve ? "APPROVED" : "REJECTED";
        if (approve) {
            user.status("ACTIVE");
            if (!request.str("originalName").equals(user.str("name")))
                throw new Problem(409, "STALE", "原姓名已变更，请驳回并让本人重新申请");
            db.exec(
                    "update sys_user set name=?,version=version+1 where id=?",
                    request.str("requestedName"),
                    uid);
        }
        db.exec(
                "update name_request set status=?,reason=?,reviewer_id=?,reviewed_at=? where id=?",
                status,
                approve ? null : in.text("reason", 300),
                admin,
                now(),
                id);
        db.exec(
                "insert into notification(recipient_id,category,summary,link)"
                    + " values(?,'业务',?,'/profile')",
                uid,
                approve ? "姓名修改已通过" : "姓名修改已驳回，请查看原因");
        event("ACCOUNT", uid, approve ? "NAME_APPROVE" : "NAME_REJECT", "PENDING", status, null);
        return Api.ok(status);
    }
}
