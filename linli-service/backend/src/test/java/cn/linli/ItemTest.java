package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class ItemTest extends ApiTest {
    @Test
    void chooseOne() throws Exception {
        var owner = login("resident");
        var n = login("neighbor");
        var f = login("friend");
        var s = login("staff");
        var in =
                data(
                        "name",
                        "旧书",
                        "categoryId",
                        category("ITEM"),
                        "conditionText",
                        "八成新",
                        "description",
                        "一套");
        String path = "/items/" + owner.create("/items", in).get("id").asText();
        n.call("GET", path, null, 404);
        s.action(path + "/review", 0, "decision", "REJECT", "note", "补充说明");
        in.put("version", 1);
        owner.post(path + "/resubmit", in);
        s.action(path + "/review", 2, "decision", "APPROVE");
        owner.call("POST", path + "/intents", data(), 403);
        var tid = n.post(path + "/intents", data()).get("id").asText();
        f.post(path + "/intents", data());
        n.call("GET", path + "/intents", null, 404);
        assertTrue(owner.get(path + "/intents").get("records").get(0).get("contact").isNull());
        owner.action(path + "/select", 3, "intentId", tid);
        owner.call("POST", path + "/select", data("version", 3, "intentId", tid), 409);
        assertEquals(
                "NOT_SELECTED", f.get("/me/intents").get("records").get(0).get("status").asText());
        assertTrue(n.get("/me/intents").get("records").get(0).get("contact").isTextual());
        owner.action(path + "/complete", 4);
        assertTrue(n.get("/me/intents").get("records").get(0).get("contact").isNull());
    }

    @Test
    void withdrawThenOffline() throws Exception {
        var o = login("resident");
        var n = login("neighbor");
        var s = login("staff");
        String path =
                "/items/"
                        + o.create(
                                        "/items",
                                        data(
                                                "name",
                                                "书",
                                                "categoryId",
                                                category("ITEM"),
                                                "conditionText",
                                                "新",
                                                "description",
                                                "一册"))
                                .get("id")
                                .asText();
        s.action(path + "/review", 0, "decision", "APPROVE");
        n.post(path + "/intents", data());
        n.action(path + "/intents/me/withdraw", 0);
        var tid = n.post(path + "/intents", data()).get("id");
        o.action(path + "/select", 1, "intentId", tid);
        s.action(path + "/offline", 2, "reason", "交接失败");
        assertEquals("CLOSED", n.get("/me/intents").get("records").get(0).get("status").asText());
        o.call("POST", path + "/complete", data("version", 3), 409);
    }
}
