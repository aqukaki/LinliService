package cn.linli;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;

import jakarta.servlet.http.*;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/api/v1")
class AuthController {
    private final Db db;
    private final PasswordEncoder passwords;
    private final AccountMapper accounts;
    private final String dummy;
    private final RecoveryController recovery;
    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

    record Attempt(long until, int count) {}

    AuthController(Db db, PasswordEncoder passwords, AccountMapper accounts, RecoveryController recovery) {
        this.recovery = recovery;
        this.db = db;
        this.passwords = passwords;
        this.accounts = accounts;
        dummy = passwords.encode(UUID.randomUUID().toString());
    }

    @GetMapping("/auth/csrf")
    Api csrf(CsrfToken token) {
        return Api.ok(Map.of("token", token.getToken()));
    }

    @GetMapping("/public/houses")
    Api houses(@RequestParam(required = false) Long buildingId) {
        return Api.ok(
                db.list(
                        """
select h.id,h.building_id,b.name as building_name,h.room_no from house h
join building b on b.id=h.building_id where b.enabled=true and h.enabled=true
"""
                                + (buildingId == null ? "" : " and b.id=?")
                                + " order by b.id,h.room_no",
                        buildingId == null ? new Object[] {} : new Object[] {buildingId}));
    }

    @GetMapping("/options")
    Api options(@RequestParam String groupCode) {
        return Api.ok(
                db.list(
                        "select id,code,name from dict_entry where group_code=? and enabled=true"
                            + " order by sort_no,id",
                        groupCode));
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Api register(@RequestBody Input in, HttpServletRequest req, HttpServletResponse res) {
        if (!Set.of("username", "name", "password", "phone", "houseId", "trustDevice").containsAll(in.keySet()))
            throw Problem.invalid("role");
        long house = in.id("houseId");
        checkHouse(db, house);
        Account a = new Account();
        a.username = in.username();
        a.passwordHash = passwords.encode(in.password("password"));
        a.name = in.text("name", 40);
        a.houseId = house;
        a.phone = in.phone("phone");
        a.roleId = 1L;
        a.status = "PENDING";
        accounts.insert(a);
        if ("true".equals(in.get("trustDevice"))) recovery.enroll(a.id, 0, req, res);
        db.event(a.id, "RESIDENT", "ACCOUNT", a.id, "REGISTER", null, "PENDING", null);
        return Api.ok(Map.of("id", a.id.toString(), "status", a.status));
    }

    static void checkHouse(Db db, long id) {
        Row r =
                db.one(
                        "select h.enabled,b.enabled as building_enabled from house h join building"
                            + " b on b.id=h.building_id where h.id=? for update",
                        id);
        if (!r.flag("enabled") || !r.flag("buildingEnabled")) throw Problem.invalid("houseId");
    }

    @PostMapping("/auth/login")
    @Transactional
    Api login(@RequestBody Input in, HttpServletRequest req, HttpServletResponse res) {
        String username = in.username(), key = req.getRemoteAddr() + ":" + username;
        long now = System.currentTimeMillis();
        attempts.entrySet().removeIf(e -> e.getValue().until <= now);
        if (attempts.getOrDefault(key, new Attempt(0, 0)).count >= 6)
            throw new Problem(429, "TOO_MANY_ATTEMPTS", "请一分钟后重试");
        var a = accounts.selectOne(new QueryWrapper<Account>().eq("username", username));
        if (!passwords.matches(in.password("password"), a == null ? dummy : a.passwordHash)
                || a == null) {
            attempts.compute(key, (k, v) -> new Attempt(now + 60000, v == null ? 1 : v.count + 1));
            throw new Problem(401, "BAD_CREDENTIALS", "登录名或密码错误");
        }
        attempts.remove(key);
        if (!"ACTIVE".equals(a.status)) {
            String note =
                    db.one("select review_note from sys_user where id=?", a.id).str("reviewNote");
            throw new Problem(
                    403,
                    "ACCOUNT_" + a.status,
                    switch (a.status) {
                        case "PENDING" -> "登记成功，等待社区核对";
                        case "REJECTED" -> "核对未通过，请联系管理员：" + note;
                        default -> "账号已停用";
                    });
        }
        if ("true".equals(in.get("trustDevice")) && a.roleId == 1 && !a.mustChangePassword)
            recovery.enroll(a.id, a.sessionVersion, req, res);
        var r = profile(a.id);
        if (req.getSession(false) != null) req.getSession().invalidate();
        req.getSession(true)
                .setAttribute(
                        "user",
                        new User(a.id, r.str("role"), a.sessionVersion, a.mustChangePassword));
        return Api.ok(r);
    }

    @PostMapping("/auth/logout")
    Api logout(HttpSession session) {
        session.invalidate();
        return Api.ok(null);
    }

    Row profile(long id) {
        return db.one(
                """
select u.id,u.username,u.name,u.phone,u.version,u.must_change_password,r.code as role,b.name as building_name,h.room_no,
(select id from profile_avatar where user_id=u.id) as avatar_id
from sys_user u join sys_role r on u.role_id=r.id left join house h on h.id=u.house_id
left join building b on b.id=h.building_id where u.id=?
""",
                id);
    }

    @GetMapping("/me")
    Api me() {
        return Api.ok(profile(User.me().id()));
    }

    @PatchMapping("/me")
    @Transactional
    Api update(@RequestBody Input in) {
        long id = User.me().id();
        if (!Set.of("phone", "version").containsAll(in.keySet())) throw Problem.invalid("phone");
        in.version(db.lock("sys_user", id));
        db.exec("update sys_user set phone=?,version=version+1 where id=?", in.phone("phone"), id);
        return me();
    }

    @PostMapping("/me/password")
    @Transactional
    Api change(@RequestBody Input in, HttpSession session) {
        long id = User.me().id();
        Row r = db.lock("sys_user", id);
        if (!passwords.matches(in.password("oldPassword"), r.str("passwordHash")))
            throw new Problem(400, "INVALID_FIELD", "原密码错误");
        String next = in.password("newPassword");
        recovery.clear(id);
        if (next.equals(in.get("oldPassword")))
            throw new Problem(400, "INVALID_FIELD", "新密码须与原密码不同");
        db.exec(
                "update sys_user set"
                    + " password_hash=?,must_change_password=false,version=version+1,session_version=session_version+1"
                    + " where id=?",
                passwords.encode(next),
                id);
        session.invalidate();
        return Api.ok(null);
    }
}
