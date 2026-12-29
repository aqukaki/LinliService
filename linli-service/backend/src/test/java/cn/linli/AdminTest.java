package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class AdminTest extends ApiTest {
    @Test
    void approveAndDisable() throws Exception {
        var a = login("admin");
        var c = new Client();
        var input =
                data(
                        "username",
                        "newuser",
                        "password",
                        PASSWORD,
                        "name",
                        "甲",
                        "houseId",
                        1,
                        "phone",
                        "13800000001");
        var id = c.create("/auth/register", input).path("id").asText();
        String path = "/admin/users/" + id;
        a.action(path + "/review", 0, "decision", "REJECT", "note", "核对房屋");
        a.action(path + "/review", 1, "decision", "APPROVE");
        var r = login("newuser");
        a.action(path + "/disable", 2, "reason", "已迁出");
        r.call("GET", "/me", null, 401);
        a.action(path + "/enable", 3);
        assertTrue(a.get("/admin/events?targetId=" + id).path("total").asInt() >= 5);
        assertFalse(a.get("/admin/users").toString().contains("passwordHash"));
    }

    @Test
    void roleIsolation() throws Exception {
        var a = login("admin");
        var s = login("staff");
        s.call("GET", "/admin/events", null, 403);
        a.call(
                "POST",
                "/admin/users/" + a.me.get("id").asText() + "/disable",
                data("version", 0),
                403);
        a.action("/admin/users/" + s.me.get("id").asText() + "/role", 0, "role", "ADMIN");
        s.call("GET", "/me", null, 401);
        var temp =
                data(
                        "name",
                        "乙",
                        "username",
                        "newstaff",
                        "password",
                        PASSWORD,
                        "role",
                        "STAFF",
                        "phone",
                        "13800000008");
        a.create("/admin/users", temp);
        var t = login("newstaff");
        t.call("GET", "/options?groupCode=ITEM", null, 403);
        t.post("/me/password", data("oldPassword", PASSWORD, "newPassword", "Another@1"));
    }
}
