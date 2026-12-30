package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class ProfileTest extends ApiTest {
  String captcha(Client c) throws Exception {
    assertTrue(c.post("/auth/captcha", data()).asText().startsWith("data:image/png;base64,"));
    return ((RecoveryController.Challenge) c.session.getAttribute("challenge")).answer();
  }

  @Test
  void allRoles() throws Exception {
    for (String account : new String[] {"admin", "staff", "friend"}) {
      var user = login(account);
      var code = user.post("/me/recovery", data("password", PASSWORD)).asText();
      var guest = new Client();
      var input =
          data(
              "username",
              account,
              "newPassword",
              "FreshPass@12",
              "code",
              code,
              "captcha",
              captcha(guest));
      input.put("code", "incorrect");
      guest.call("POST", "/auth/reset", input, 400);
      input.put("code", code);
      guest.call("POST", "/auth/reset", input, 400);
      input.put("captcha", captcha(guest));
      guest.post("/auth/reset", input);
      user.call("GET", "/me", null, 401);
      var again = new Client();
      input.put("captcha", captcha(again));
      input.put("newPassword", "OtherPass@12");
      again.call("POST", "/auth/reset", input, 400);
      again.post("/auth/login", data("username", account, "password", "FreshPass@12"));
    }
  }

  @Test
  void selfService() throws Exception {
    var c = new Client();
    long house = db.count("select min(id) from house where enabled=true");
    var id =
        c.create(
                "/auth/register",
                data(
                    "username",
                    "newuser",
                    "name",
                    "新住户",
                    "phone",
                    "13812345678",
                    "houseId",
                    house,
                    "password",
                    PASSWORD,
                    "trustDevice",
                    true))
            .get("id")
            .asText();
    assertTrue(c.device.isHttpOnly());
    var other = new Client();
    c.address = other.address = "127.0.0.2";
    var input =
        data(
            "username",
            "newuser",
            "method",
            "device",
            "newPassword",
            "Another@123",
            "captcha",
            captcha(other));
    other.call("POST", "/auth/reset", input, 400);
    input.put("captcha", captcha(c));
    c.post("/auth/reset", input);
    assertEquals("PENDING", db.one("select status from sys_user where id=?", id).str("status"));
    other.device = c.device;
    input.put("captcha", captcha(other));
    input.put("newPassword", "NextPass@123");
    other.call("POST", "/auth/reset", input, 400);
    var active = new Client();
    active.post(
        "/auth/login", data("username", "neighbor", "password", PASSWORD, "trustDevice", true));
    other.device = active.device;
    input.put("captcha", captcha(other));
    input.put("username", "neighbor");
    other.post("/auth/reset", input);
    active.csrf();
    active.call("GET", "/me", null, 401);
  }

  @Test
  void callback() throws Exception {
    var c = new Client();
    var a = login("admin");
    var u = login("resident");
    var phone = u.me.get("phone").asText();
    for (String value : new String[] {phone, phone})
      c.post("/auth/callback", data("username", "resident", "phone", value, "captcha", captcha(c)));
    u.call("GET", "/admin/recovery-callbacks", null, 403);
    var list = a.get("/admin/recovery-callbacks");
    assertEquals(1, list.size());
    assertEquals(phone, list.get(0).get("phone").asText());
    a.post("/me/recovery", data("userId", u.me.get("id").asText(), "password", PASSWORD));
    assertEquals(0, a.get("/admin/recovery-callbacks").size());
  }

  @Test
  void changes() throws Exception {
    var r = login("resident");
    var a = login("admin");
    var s = login("staff");
    var body =
        data("username", "neighbor", "version", r.me.get("version").asInt(), "password", PASSWORD);
    r.call("POST", "/me/username", body, 409);
    body.put("username", "new_resident");
    r.post("/me/username", body);
    assertEquals("new_resident", r.get("/me").get("username").asText());
    s.call("POST", "/me/username", body, 403);
    var name = data("name", "新名字");
    var id = r.post("/me/name-request", name).get("id").asText();
    assertNotEquals("新名字", r.get("/me").get("name").asText());
    r.call("POST", "/me/name-request", name, 409);
    s.call("POST", "/admin/name-requests/" + id, data("decision", "APPROVE"), 403);
    a.post("/admin/name-requests/" + id, data("decision", "REJECT", "reason", "请核对"));
    id = r.post("/me/name-request", name).get("id").asText();
    a.post("/admin/name-requests/" + id, data("decision", "APPROVE"));
    assertEquals("新名字", r.get("/me").get("name").asText());
    var assist = data("userId", r.me.get("id").asText(), "password", PASSWORD);
    s.call("POST", "/me/recovery", assist, 403);
    assertTrue(a.post("/me/recovery", assist).asText().length() > 20);
  }
}
