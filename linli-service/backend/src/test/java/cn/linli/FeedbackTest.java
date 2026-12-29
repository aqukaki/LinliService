package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class FeedbackTest extends ApiTest {
    @Test
    void feedbackRequiresReply() throws Exception {
        var r = login("resident");
        var s = login("staff");
        for (var category : db.list("select id from dict_entry where group_code='FEEDBACK'")) {
            var in =
                    data(
                            "kind",
                            "FEEDBACK",
                            "categoryId",
                            category.id(),
                            "title",
                            "意见",
                            "description",
                            "补充绿化");
            String path = "/tickets/" + r.create("/tickets", in).get("id").asText();
            s.action(path + "/accept", 0);
            s.call("POST", path + "/complete", data("version", 1, "note", " "), 400);
            s.action(path + "/complete", 1, "note", "已补种");
            assertEquals("已补种", r.get(path).get("result").asText());
            r.call("POST", path + "/review", data("score", 5), 409);
            login("neighbor").call("GET", path, null, 404);
        }
        assertEquals(2, r.get("/tickets?kind=FEEDBACK").get("total").asInt());
    }
}
