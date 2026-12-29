package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;

@Transactional
class VisitTest extends ApiTest {
    @Test
    void reviewAndTime() throws Exception {
        var r = login("resident");
        var s = login("staff");
        var t = OffsetDateTime.now().plusDays(1);
        var m =
                data(
                        "visitorName",
                        "小明",
                        "visitorPhone",
                        "13800000000",
                        "startAt",
                        t.toString(),
                        "endAt",
                        t.minusHours(1).toString(),
                        "purpose",
                        "探亲");
        r.key = "bad";
        r.call("POST", "/visits", m, 400);
        m.put("endAt", t.plusHours(1).toString());
        String path = "/visits/" + r.create("/visits", m).get("id").asText();
        login("neighbor").call("GET", path, null, 404);
        assertEquals(1, s.get("/visits?displayStatus=PENDING").get("total").asInt());
        s.action(path + "/review", 0, "decision", "APPROVE");
        r.action(path + "/cancel", 1);
        assertEquals("CANCELLED", r.get(path).get("status").asText());
        String id = r.create("/visits", m).get("id").asText();
        db.exec("update visit set start_at=? where id=?", LocalDateTime.of(2000, 1, 1, 1, 0), id);
        assertEquals("EXPIRED", s.get("/visits/" + id).get("displayStatus").asText());
        s.call("POST", "/visits/" + id + "/review", data("decision", "APPROVE", "version", 0), 409);
        assertEquals(0, s.get("/visits?status=PENDING").get("total").asInt());
    }
}
