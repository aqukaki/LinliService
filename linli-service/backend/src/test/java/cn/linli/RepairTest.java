package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class RepairTest extends ApiTest {
    @Test
    void fullFlowAndPrivacy() throws Exception {
        var r = login("resident");
        var s = login("staff");
        var in =
                data(
                        "kind",
                        "REPAIR",
                        "categoryId",
                        category("REPAIR"),
                        "title",
                        "灯坏了",
                        "description",
                        "楼道",
                        "location",
                        "二楼",
                        "phone",
                        "13800000001");
        String id = r.create("/tickets", in).get("id").asText();
        assertEquals(id, r.post("/tickets", in).get("id").asText());
        in.put("title", "其他");
        r.call("POST", "/tickets", in, 409);
        String path = "/tickets/" + id;
        login("neighbor").call("GET", path, null, 404);
        login("admin").call("POST", path + "/accept", data("version", 0), 403);
        s.action(path + "/accept", 0);
        s.call("POST", path + "/accept", data("version", 0), 409);
        s.action(path + "/progress", 1, "note", "备件到货");
        s.action(path + "/complete", 2, "note", "修好");
        r.post(path + "/review", data("score", 5));
        r.call("POST", path + "/review", data("score", 4), 409);
        assertEquals(5, r.get(path).get("history").size());
        assertEquals(1, r.get("/tickets?keyword=BX-" + id).get("total").asInt());
    }

    @Test
    void cancelAndReturn() throws Exception {
        var c = login("resident");
        var in =
                data(
                        "kind",
                        "REPAIR",
                        "categoryId",
                        category("REPAIR"),
                        "title",
                        "灯",
                        "description",
                        "暗",
                        "location",
                        "二楼",
                        "phone",
                        "13800000001");
        String first = "/tickets/" + c.create("/tickets", in).get("id").asText();
        c.action(first + "/cancel", 0);
        var s = login("staff");
        s.call("POST", first + "/accept", data("version", 1), 409);
        String second = "/tickets/" + c.create("/tickets", in).get("id").asText();
        s.call("POST", second + "/return", data("version", 0), 400);
        s.action(second + "/return", 0, "note", "补充位置");
        assertEquals("补充位置", c.get(second).get("result").asText());
    }
}
