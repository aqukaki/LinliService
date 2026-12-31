package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class ChatGroupTest extends ApiTest {
    @Test
    void fuzzyPeopleSearch() throws Exception {
        var r = login("resident");
        var s = login("staff");
        assertTrue(s.get("/chat/people?name=小禾").toString().contains("周小禾"));
        assertTrue(r.get("/chat/people?name=悦").toString().contains("李悦"));
        assertTrue(r.get("/chat/people?name=吴").toString().contains("吴青"));
        assertFalse(r.get("/chat/people").toString().contains("吴青"));
        assertFalse(r.get("/chat/people?name=%25").toString().contains("吴青"));
        assertFalse(r.get("/chat/people?name=_").toString().contains("吴青"));
    }

    @Test
    void staffCreatesGroupAndInvitesMembers() throws Exception {
        var s = login("staff");
        var r = login("resident");
        var n = login("neighbor");
        String rid = r.me.get("id").asText(), nid = n.me.get("id").asText();
        r.call("POST", "/chat/groups", data("name", "居民自建群"), 403);
        s.call("POST", "/chat/groups", data("name", " "), 400);
        s.call("POST", "/chat/groups", data("name", "x".repeat(41)), 400);

        String gid =
                s.post("/chat/groups", data("name", "1 栋互助群", "members", rid)).asText();
        assertTrue(s.get("/chat/groups").toString().contains("1 栋互助群"));
        assertTrue(r.get("/chat/groups").toString().contains("1 栋互助群"));
        assertFalse(n.get("/chat/groups").toString().contains("1 栋互助群"));

        n.call("GET", "/chat/groups/" + gid, null, 404);
        n.call("POST", "/chat/groups/" + gid, data("body", "hi", "requestId", "x"), 404);
        n.call("GET", "/chat/groups/" + gid + "/members", null, 404);

        var msg = data("body", "大家好", "requestId", "g1");
        assertEquals(r.post("/chat/groups/" + gid, msg), r.post("/chat/groups/" + gid, msg));
        s.call("POST", "/chat/groups/" + gid, data("body", " ", "requestId", "x"), 400);
        r.call(
                "POST",
                "/chat/groups/" + gid,
                data("body", "大家好", "requestId", "g1"),
                200);

        assertEquals(1, s.get("/chat/unread").asInt());
        assertEquals(0, r.get("/chat/unread").asInt());
        var members = s.get("/chat/groups/" + gid + "/members");
        assertEquals(2, members.get("members").size());
        assertEquals(s.me.get("id").asText(), members.get("ownerId").asText());

        long admin = db.count("select id from sys_user where username='admin'");
        r.call("POST", "/chat/groups/" + gid + "/members", data("members", nid), 403);
        s.call("POST", "/chat/groups/" + gid + "/members", data("members", String.valueOf(admin)), 400);
        s.call("POST", "/chat/groups/" + gid + "/members", data("members", " "), 400);

        s.post("/chat/groups/" + gid + "/members", data("members", nid));
        assertEquals(3, s.get("/chat/groups/" + gid + "/members").get("members").size());
        assertTrue(n.get("/chat/groups").toString().contains("1 栋互助群"));
        assertEquals(0, n.get("/chat/unread").asInt());
        var history = n.get("/chat/groups/" + gid);
        assertEquals(1, history.get("records").size());
        assertEquals("大家好", history.at("/records/0/body").asText());
        assertEquals("周小禾", history.at("/records/0/senderName").asText());
        assertEquals("RESIDENT", history.at("/records/0/senderRole").asText());
        assertTrue(history.at("/records/0/senderAvatarId").isNull());
        long avatar =
                db.insert(
                        "insert into profile_avatar(user_id,content) values(?,?)",
                        Long.parseLong(rid),
                        new byte[] {1, 2, 3});
        assertEquals(
                Long.toString(avatar),
                n.get("/chat/groups/" + gid).at("/records/0/senderAvatarId").asText());

        String last = history.at("/records/0/id").asText();
        s.post("/chat/groups/" + gid + "/read", data("last", last));
        assertEquals(0, s.get("/chat/unread").asInt());
        r.call("POST", "/chat/groups/" + gid + "/read", data("last", last), 200);

        n.post("/chat/groups/" + gid, data("body", "收到", "requestId", "g2"));
        assertEquals(1, r.get("/chat/unread").asInt());
        assertEquals(1, s.get("/chat/unread").asInt());
        assertEquals(0, n.get("/chat/unread").asInt());
        assertEquals(2, n.get("/chat/groups/" + gid).get("records").size());
        assertEquals(1, s.get("/chat/groups").at("/0/unread").asInt());
        assertEquals("收到", s.get("/chat/groups").at("/0/preview").asText());
    }

    @Test
    void ownerDissolvesGroup() throws Exception {
        var s = login("staff");
        var r = login("resident");
        var n = login("neighbor");
        String gid = s.post("/chat/groups", data("name", "待解散群")).asText();
        s.post("/chat/groups/" + gid + "/members", data("members", r.me.get("id").asText()));
        r.post("/chat/groups/" + gid, data("body", "明天见", "requestId", "d1"));
        assertEquals(1, s.get("/chat/unread").asInt());

        r.call("DELETE", "/chat/groups/" + gid, null, 403);
        n.call("DELETE", "/chat/groups/" + gid, null, 403);
        s.call("DELETE", "/chat/groups/" + gid, null, 200);

        assertFalse(s.get("/chat/groups").toString().contains("待解散群"));
        assertFalse(r.get("/chat/groups").toString().contains("待解散群"));
        s.call("GET", "/chat/groups/" + gid, null, 404);
        r.call("GET", "/chat/groups/" + gid, null, 404);
        r.call("GET", "/chat/groups/" + gid + "/members", null, 404);
        assertEquals(0, s.get("/chat/unread").asInt());
        assertEquals(0, r.get("/chat/unread").asInt());
        long id = Long.parseLong(gid);
        assertEquals(
                0, db.count("select count(*) from chat_group_message where group_id=?", id));
        assertEquals(
                0, db.count("select count(*) from chat_group_member where group_id=?", id));
        s.call("DELETE", "/chat/groups/" + gid, null, 404);
    }

    @Test
    void memberLeavesGroup() throws Exception {
        var s = login("staff");
        var r = login("resident");
        var n = login("neighbor");
        String gid = s.post("/chat/groups", data("name", "可退群")).asText();
        s.post("/chat/groups/" + gid + "/members", data("members", r.me.get("id").asText()));
        r.post("/chat/groups/" + gid, data("body", "我先走了", "requestId", "l1"));
        assertEquals(1, s.get("/chat/unread").asInt());

        n.call("DELETE", "/chat/groups/" + gid + "/members/me", null, 404);
        r.call("DELETE", "/chat/groups/" + gid + "/members/me", null, 200);
        assertFalse(r.get("/chat/groups").toString().contains("可退群"));
        r.call("GET", "/chat/groups/" + gid, null, 404);
        r.call("GET", "/chat/groups/" + gid + "/members", null, 404);
        r.call("POST", "/chat/groups/" + gid, data("body", "x", "requestId", "l2"), 404);
        r.call("DELETE", "/chat/groups/" + gid + "/members/me", null, 404);
        assertEquals(1, s.get("/chat/groups/" + gid + "/members").get("members").size());
        assertEquals(1, s.get("/chat/groups/" + gid).get("records").size());
        s.call("DELETE", "/chat/groups/" + gid + "/members/me", null, 409);
        assertEquals(1, s.get("/chat/groups/" + gid + "/members").get("members").size());
    }

    @Test
    void groupPagingAndMembershipIsolation() throws Exception {
        var s = login("staff");
        var r = login("resident");
        String gid = s.post("/chat/groups", data("name", "邻里群")).asText();
        s.post("/chat/groups/" + gid + "/members", data("members", r.me.get("id").asText()));
        for (int i = 0; i < 42; i++)
            r.post("/chat/groups/" + gid, data("body", "hello", "requestId", "p" + i));
        var page = s.get("/chat/groups/" + gid);
        assertTrue(page.get("more").asBoolean());
        var older =
                s.get("/chat/groups/" + gid + "?before=" + page.at("/records/0/id").asText());
        assertEquals(2, older.get("records").size());
        assertFalse(older.get("more").asBoolean());

        var other = login("neighbor");
        other.call("GET", "/chat/groups/" + gid, null, 404);
        other.call(
                "POST",
                "/chat/groups/" + gid + "/read",
                data("last", page.at("/records/0/id").asText()),
                404);
        s.call(
                "POST",
                "/chat/groups/" + gid + "/read",
                data("last", "9223372036854775807"),
                404);
        db.exec("update sys_user set status='DISABLED' where username='resident'");
        s.call("GET", "/chat/groups/" + gid, null, 200);
    }
}
