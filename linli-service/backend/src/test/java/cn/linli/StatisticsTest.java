package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class StatisticsTest extends ApiTest {
    @Test
    void datesAndTotals() throws Exception {
        var a = login("admin");
        var s = login("staff");
        var r = login("resident");
        var in =
                data(
                        "title",
                        "水管",
                        "description",
                        "滴水",
                        "phone",
                        "13800000001",
                        "location",
                        "一楼",
                        "kind",
                        "REPAIR",
                        "categoryId",
                        category("REPAIR"));
        for (int i = 0; i < 3; i++) {
            String id = r.create("/tickets", in).get("id").asText();
            db.exec(
                    "update ticket set created_at=? where id=?",
                    i == 2 ? "2026-02-01 00:00:00" : "2026-01-01 00:00:00",
                    id);
            if (i == 0) {
                s.action("/tickets/" + id + "/accept", 0);
                s.action("/tickets/" + id + "/complete", 1, "note", "已修");
            }
        }
        var stats = a.get("/admin/statistics?from=2026-01-01&to=2026-01-31");
        assertEquals(2, stats.get("repairs").get("total").asInt());
        assertEquals(50.0, stats.get("repairs").get("completionRate").asDouble());
        assertTrue(stats.get("feedback").get("completionRate").isNull());
        assertFalse(stats.toString().contains("滴水"));
        s.call("GET", "/admin/statistics", null, 403);
    }
}
