package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class ChatTest extends ApiTest {
    @Test
    void typingIsPrivateAndStopsOnSend() throws Exception {
        var r = login("resident");
        var s = login("staff");
        var n = login("neighbor");
        String rp = "/chat/" + r.me.get("id").asText();
        String sp = "/chat/" + s.me.get("id").asText();
        r.post(sp + "/typing", data("state", "start"));
        assertTrue(s.get(rp).get("typing").asBoolean());
        assertFalse(n.get(rp).get("typing").asBoolean());
        assertEquals(0, s.get(rp).get("records").size());
        r.post(sp + "/typing", data("state", "stop"));
        assertFalse(s.get(rp).get("typing").asBoolean());
        r.post(sp + "/typing", data("state", "start"));
        r.post(sp, data("body", "你好", "requestId", "hello"));
        assertFalse(s.get(rp).get("typing").asBoolean());
    }

    @Test
    void conversation() throws Exception {
        var r = login("resident");
        var s = login("staff");
        var n = login("neighbor");
        var a = login("admin");
        String rp = "/chat/" + r.me.get("id").asText(), sp = "/chat/" + s.me.get("id").asText();
        var text = data("body", "预约咨询", "requestId", "one");
        assertEquals(r.post(sp, text), r.post(sp, text));
        assertEquals(1, s.get("/chat/unread").asInt());
        assertEquals("预约咨询", s.get("/chat/people").at("/0/preview").asText());
        assertEquals(0, n.get(sp).get("records").size());
        assertFalse(n.get("/chat/people").toString().contains("预约咨询"));
        var m = s.get(rp).at("/records/0");
        s.post(rp + "/read", data("first", m.get("id").asText(), "last", m.get("id").asText()));
        assertEquals(0, s.get("/chat/unread").asInt());
        assertTrue(r.get(sp).at("/records/0/readAt").isTextual());
        s.post(rp, data("body", "您好", "requestId", "reply"));
        assertEquals("您好", r.get("/chat/people").at("/0/preview").asText());
        assertEquals(2, r.get(sp).get("records").size());
        a.call("GET", rp, null, 403);
        r.call("POST", rp, text, 403);
        r.call("POST", "/chat/" + a.me.get("id").asText(), text, 404);
        r.call("POST", sp, data("body", " ", "requestId", "x"), 400);
    }

    @Test
    void clearOnlyPurgesSharedHistory() throws Exception {
        var r = login("resident");
        var n = login("neighbor");
        var s = login("staff");
        String rp = "/chat/" + r.me.get("id").asText(), np = "/chat/" + n.me.get("id").asText();
        String first = r.post(np, data("body", "旧消息", "requestId", "first")).asText();
        var clear = data("last", first);
        s.call("POST", rp + "/clear", clear, 404);
        n.post(rp + "/clear", clear);
        assertEquals(0, n.get("/chat/unread").asInt());
        assertFalse(n.get("/chat/people").toString().contains("旧消息"));
        assertEquals(0, n.get(rp).get("records").size());
        assertEquals(1, r.get(np).get("records").size());
        assertEquals(0, n.post(rp + "/read", data("first", first, "last", first)).asInt());
        String next = n.post(rp, data("body", "新消息", "requestId", "next")).asText();
        assertEquals(1, n.get(rp).get("records").size());
        assertEquals(2, r.get(np).get("records").size());
        r.post(np + "/clear", data("last", next));
        assertEquals(0, db.count("select count(*) from direct_message where id=?", first));
        assertEquals("新消息", n.get(rp).at("/records/0/body").asText());
        assertEquals(0, r.get(np).get("records").size());
        n.post(rp + "/clear", data("last", next));
        n.post(rp + "/clear", clear);
        assertEquals(0, db.count("select count(*) from direct_message where id=?", next));
    }

    @Test
    void peersAndPaging() throws Exception {
        var r = login("resident");
        var n = login("neighbor");
        var s = login("staff");
        assertFalse(r.get("/chat/people").toString().contains("吴青"));
        assertTrue(r.get("/chat/people?name=吴青").toString().contains("吴青"));
        String np = "/chat/" + n.me.get("id").asText();
        for (int i = 0; i < 42; i++) r.post(np, data("body", "hello", "requestId", "n" + i));
        var page = r.get(np);
        assertTrue(page.get("more").asBoolean());
        assertEquals(
                2,
                r.get(np + "?before=" + page.at("/records/0/id").asText()).get("records").size());
        db.exec("update sys_user set role_id=2 where username='friend'");
        s.post(
                "/chat/" + db.count("select id from sys_user where username='friend'"),
                data("body", "工作交接", "requestId", "staff"));
        db.exec("update sys_user set status='DISABLED' where username='neighbor'");
        r.call("GET", np, null, 404);
        r.call("POST", np, data("body", "x", "requestId", "x"), 409);
    }
}
