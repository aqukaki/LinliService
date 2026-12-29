package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

class ActivityTest extends ApiTest {
    String publish(Client s) throws Exception {
        var t = OffsetDateTime.now().plusDays(2);
        var in =
                data(
                        "title",
                        "读书会",
                        "description",
                        "分享",
                        "location",
                        "广场",
                        "capacity",
                        1,
                        "deadline",
                        t.minusDays(1).toString(),
                        "startAt",
                        t.toString(),
                        "endAt",
                        t.plusHours(2).toString());
        String path = "/activities/" + s.create("/activities", in).get("id").asText();
        s.action(path + "/publish", 0);
        return path;
    }

    @Test
    void lastPlaceRace() throws Exception {
        var s = login("staff");
        var r = login("resident");
        var n = login("neighbor");
        String path = publish(s);
        String id = path.substring(path.lastIndexOf('/') + 1);
        try {
            assertSingleWinner(path + "/enrollments", r, data(), n, data());
            assertEquals(1, s.get(path + "/enrollments").get("total").asInt());
        } finally {
            db.exec(
                    "delete from operation_event where target_type='ENROLLMENT' and target_id in"
                        + " (select id from enrollment where activity_id=?)",
                    id);
            db.exec("delete from operation_event where target_type='ACTIVITY' and target_id=?", id);
            db.exec("delete from enrollment where activity_id=?", id);
            db.exec("delete from activity where id=?", id);
        }
    }

    @Test
    @Transactional
    void enrollAndCancel() throws Exception {
        var s = login("staff");
        var r = login("resident");
        String path = publish(s);
        r.post(path + "/enrollments", data());
        r.call("POST", path + "/enrollments", data(), 409);
        r.action(path + "/enrollments/me/cancel", 0);
        r.post(path + "/enrollments", data());
        assertEquals("FULL", r.get(path).get("phase").asText());
        s.action(path + "/cancel", 1, "reason", "下雨");
        assertEquals("CANCELLED_BY_EVENT", r.get(path).get("enrollmentStatus").asText());
        r.call("GET", path + "/enrollments", null, 403);
    }
}
