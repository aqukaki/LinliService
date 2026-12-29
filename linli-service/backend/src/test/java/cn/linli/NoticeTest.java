package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class NoticeTest extends ApiTest {
    @Test
    void visibility() throws Exception {
        var s = login("staff");
        var r = login("resident");
        var body = data("title", "停水", "body", "今天", "categoryId", category("NOTICE"));
        String path = "/notices/" + s.create("/notices", body).get("id").asText();
        r.call("GET", path, null, 404);
        s.action(path + "/publish", 0);
        assertEquals(1, r.get("/notices?keyword=停水").get("total").asInt());
        s.action(path + "/withdraw", 1);
        r.call("GET", path, null, 404);
        body.put("version", 2);
        body.put("title", "停水更正");
        s.call("PATCH", path, body, 200);
        s.action(path + "/publish", 3);
        assertEquals("停水更正", r.get(path).get("title").asText());
        s.action(path + "/withdraw", 4);
        s.action(path + "/delete", 5);
        s.call("GET", path, null, 404);
    }
}
