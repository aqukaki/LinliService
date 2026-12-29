package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class AuthTest extends ApiTest {
    @Test
    void sessionAndRole() throws Exception {
        var c = new Client();
        c.call("GET", "/me", null, 401);
        c = new Client();
        c.call("POST", "/auth/login", data("username", "resident", "password", "wrong123"), 401);
        var r = login("resident");
        assertEquals("RESIDENT", r.get("/me").path("role").asText());
        r.call("GET", "/admin/users", null, 403);
        r.token = null;
        r.call("POST", "/auth/logout", null, 403);
        r.csrf();
        r.post("/auth/logout", data());
        r.call("GET", "/me", null, 401);
    }

    @Test
    void registration() throws Exception {
        var c = new Client();
        var m =
                data(
                        "username",
                        "test_user",
                        "password",
                        PASSWORD,
                        "houseId",
                        c.get("/public/houses").get(0).get("id").asText(),
                        "phone",
                        "13800000001",
                        "name",
                        "新居民",
                        "role",
                        "ADMIN");
        c.call("POST", "/auth/register", m, 400);
        m.remove("role");
        assertEquals("PENDING", c.create("/auth/register", m).path("status").asText());
        c.call("POST", "/auth/register", m, 409);
        c.call("POST", "/auth/login", m, 403);
    }

    @Test
    void profileAndPassword() throws Exception {
        var a = login("friend");
        var b = login("friend");
        a.call("PATCH", "/me", data("version", 0, "phone", "13900000000"), 200);
        assertEquals("13900000000", a.get("/me").path("phone").asText());
        a.post("/me/password", data("oldPassword", PASSWORD, "newPassword", "Changed@123"));
        b.call("GET", "/me", null, 401);
    }
}
