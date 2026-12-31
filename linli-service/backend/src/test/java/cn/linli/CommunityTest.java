package cn.linli;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

class CommunityTest extends ApiTest {
    @org.springframework.beans.factory.annotation.Autowired ActivityReminder messenger;

    @Test
    @Transactional
    void helpAndLostRequireApprovalAndBothConfirmations() throws Exception {
        var owner = login("resident");
        var staff = login("staff");
        var volunteer = login("neighbor");
        var other = login("friend");
        for (String kind : List.of("HELP", "FOUND", "LOST")) {
            var info =
                    data(
                            "kind",
                            kind,
                            "title",
                            "社区服务",
                            "category",
                            "生活",
                            "description",
                            "说明",
                            "location",
                            "广场",
                            "happenedAt",
                            OffsetDateTime.now().minusDays(1).toString());
            String path = "/posts/" + owner.create("/posts", info).get("id").asText();
            other.call("GET", path, null, 404);
            owner.call("POST", path + "/approve", data("version", 0), 403);
            staff.action(path + "/reject", 0, "reason", "请核对");
            info.put("version", 1);
            owner.post(path + "/resubmit", info);
            staff.action(path + "/approve", 2);
            owner.call("POST", path + "/apply", data("message", "自己"), 403);
            volunteer.post(path + "/apply", data("message", "仅发布人和社工可查"));
            assertFalse(other.get(path).has("replies"));
            other.post(path + "/apply", data("message", "另一位"));
            other.post(path + "/withdraw", data());
            var id = volunteer.get(path).at("/reply/id").asText();
            assertFalse(owner.get(path).has("phone"));
            var matched = owner.action(path + "/select", 3, "replyId", id);
            assertTrue(matched.has("phone"));
            assertTrue(volunteer.get(path).has("phone"));
            assertFalse(other.get(path).has("phone"));
            other.call("POST", path + "/confirm", data("version", 4), 404);
            assertEquals("MATCHED", volunteer.action(path + "/confirm", 4).get("status").asText());
            volunteer.call("POST", path + "/confirm", data("version", 5), 409);
            assertEquals("COMPLETED", owner.action(path + "/confirm", 5).get("status").asText());
            assertFalse(volunteer.get(path).has("phone"));
            if (kind.equals("HELP")) owner.action(path + "/thank", 6, "thanks", "谢谢");
        }
    }

    @Test
    @Transactional
    void photoPrivacyAndReminderCooldown() throws Exception {
        var resident = login("resident");
        var staff = login("staff");
        var neighbor = login("neighbor");
        var input =
                data(
                        "kind",
                        "REPAIR",
                        "title",
                        "灯泡",
                        "categoryId",
                        category("REPAIR"),
                        "description",
                        "坏了",
                        "location",
                        "大门",
                        "phone",
                        "13800000000");
        String id = resident.create("/tickets", input).get("id").asText();
        String path = "/tickets/" + id;
        String photos = "/api/v1/photos" + path;
        var out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(8, 8, 1), "png", out);
        var req =
                multipart(photos)
                        .file(
                                new MockMultipartFile(
                                        "file", "photo.png", "image/png", out.toByteArray()));
        var result =
                mvc.perform(req.session(resident.session).header("X-CSRF-TOKEN", resident.token))
                        .andReturn()
                        .getResponse();
        assertEquals(200, result.getStatus());
        var img =
                photos + "/" + mapper.readTree(result.getContentAsByteArray()).get("data").asText();
        assertEquals(
                "image/jpeg",
                mvc.perform(get(img).session(staff.session))
                        .andReturn()
                        .getResponse()
                        .getContentType());
        assertEquals(
                404,
                mvc.perform(get(img).session(neighbor.session))
                        .andReturn()
                        .getResponse()
                        .getStatus());
        var bad =
                multipart(photos)
                        .file(
                                new MockMultipartFile(
                                        "file", "invalid.jpg", "image/jpeg", new byte[] {1, 2, 3}));
        assertEquals(
                400,
                mvc.perform(bad.session(resident.session).header("X-CSRF-TOKEN", resident.token))
                        .andReturn()
                        .getResponse()
                        .getStatus());
        resident.call("POST", path + "/remind", data(), 409);
        db.exec(
                "update ticket set created_at=? where id=?",
                LocalDateTime.now(ZoneId.of("Asia/Shanghai")).minusDays(2),
                id);
        assertTrue(resident.post(path + "/remind", data()).get("overdue").asBoolean());
        resident.call("POST", path + "/remind", data(), 409);
        neighbor.call("POST", path + "/remind", data(), 404);
        assertEquals(1, staff.get(path).get("reminders").asInt());
        staff.action(path + "/accept", 0);
        resident.call("DELETE", img.substring(7), data(), 403);
    }

    @Test
    @Transactional
    void activityAttendanceAndReview() throws Exception {
        var s = login("staff");
        var r = login("resident");
        var t = OffsetDateTime.now().plusDays(1);
        String id =
                s.create(
                                "/activities",
                                data(
                                        "title",
                                        "活动",
                                        "location",
                                        "社区",
                                        "description",
                                        "签到",
                                        "deadline",
                                        t.minusHours(2).toString(),
                                        "startAt",
                                        t.toString(),
                                        "endAt",
                                        t.plusHours(1).toString(),
                                        "capacity",
                                        2))
                        .get("id")
                        .asText();
        String path = "/activities/" + id;
        s.action(path + "/publish", 0);
        var body = data("enrollmentId", r.post(path + "/enrollments", data()).get("id").asText());
        s.call("POST", path + "/checkin", body, 409);
        db.exec(
                "update activity set start_at=? where id=?",
                LocalDateTime.now(ZoneId.of("Asia/Shanghai")).plusHours(2),
                id);
        messenger.upcoming();
        messenger.upcoming();
        assertEquals(
                1,
                db.count(
                        "select count(*) from notification where link=? and summary like '%24%'",
                        "/r/neighbors/activities?id=" + id));
        db.exec(
                "update activity set start_at=? where id=?",
                LocalDateTime.now(ZoneId.of("Asia/Shanghai")).minusHours(2),
                id);
        s.post(path + "/checkin", body);
        s.call("POST", path + "/checkin", body, 409);
        r.call("POST", path + "/review", data("score", 5), 409);
        db.exec(
                "update activity set end_at=? where id=?",
                LocalDateTime.now(ZoneId.of("Asia/Shanghai")).minusHours(1),
                id);
        assertEquals(5, r.post(path + "/review", data("score", 5)).at("/checkin/score").asInt());
        r.call("POST", path + "/review", data("score", 4), 409);
    }

    @Test
    void facilityRaceAndPrivateMessages() throws Exception {
        var admin = login("admin");
        var staff = login("staff");
        var r = login("resident");
        var n = login("neighbor");
        String name = "场地" + UUID.randomUUID();
        String f =
                admin.post("/facilities", data("name", name, "location", "一楼")).get("id").asText();
        var t = OffsetDateTime.now().plusDays(2);
        var slot = data("startAt", t.toString(), "endAt", t.plusHours(1).toString(), "capacity", 1);
        String path = "/facilities/" + f + "/slots";
        long eventStart = db.count("select coalesce(max(id),0) from operation_event");
        long messageStart = db.count("select coalesce(max(id),0) from notification");
        try {
            r.call("POST", path, slot, 403);
            String sid = staff.post(path, slot).get("id").asText();
            staff.call("POST", path, slot, 409);
            String url = "/facilities/slots/" + sid;
            assertSingleWinner(url + "/book", r, data(), n, data());
            assertEquals(1, staff.get(url + "/roster").size());
            String user =
                    db.one(
                                    "select u.username from facility_booking b join sys_user u on"
                                        + " u.id=b.resident_id where b.slot_id=?",
                                    sid)
                            .str("username");
            var winner = user.equals("resident") ? r : n;
            var loser = winner == n ? r : n;
            var msg = winner.get("/messages").at("/records/0");
            assertEquals("设施预约成功", msg.get("summary").asText());
            var read = data("id", msg.get("id").asText());
            loser.post("/messages/read", read);
            assertTrue(winner.get("/messages").at("/records/0/readAt").isNull());
            winner.post("/messages/read", read);
            assertFalse(winner.get("/messages").at("/records/0/readAt").isNull());
            winner.post(url + "/cancel", data());
            staff.post(url + "/pause", data());
            loser.call("POST", url + "/book", data(), 409);
            staff.post(url + "/resume", data());
            loser.post(url + "/book", data());
        } finally {
            db.exec(
                    "delete from notification where id>? and link='/r/facilities?mine=1'",
                    messageStart);
            db.exec(
                    "delete from operation_event where id>? and target_type in ('SLOT','BOOKING')",
                    eventStart);
            db.exec("delete from operation_event where target_type='FACILITY' and target_id=?", f);
            db.exec(
                    "delete from facility_booking where slot_id in (select id from facility_slot"
                        + " where facility_id=?)",
                    f);
            db.exec("delete from facility_slot where facility_id=?", f);
            db.exec("delete from facility where id=?", f);
        }
    }

    @Test
    @Transactional
    void deleteOnlyReadMessages() throws Exception {
        var r = login("resident");
        var other = login("neighbor");
        long me = r.me.get("id").asLong();
        long otherId = other.me.get("id").asLong();
        long unread =
                db.insert(
                        "insert into notification(recipient_id,category,summary,link) values(?,?,?,?)",
                        me,
                        "业务",
                        "待读消息",
                        "/r/mine");
        long read =
                db.insert(
                        "insert into notification(recipient_id,category,summary,link,read_at)"
                                + " values(?,?,?,?,?)",
                        me,
                        "业务",
                        "已读消息",
                        "/r/mine",
                        LocalDateTime.now());
        long others =
                db.insert(
                        "insert into notification(recipient_id,category,summary,link,read_at)"
                                + " values(?,?,?,?,?)",
                        otherId,
                        "业务",
                        "他人消息",
                        "/r/mine",
                        LocalDateTime.now());
        r.call("DELETE", "/messages/" + unread, null, 409);
        other.call("DELETE", "/messages/" + read, null, 404);
        r.call("DELETE", "/messages/" + read, null, 200);
        assertEquals(0, db.count("select count(*) from notification where id=?", read));
        r.call("DELETE", "/messages/read", null, 200);
        assertEquals(0, db.count("select count(*) from notification where id=?", read));
        assertEquals(1, db.count("select count(*) from notification where id=?", unread));
        assertEquals(1, db.count("select count(*) from notification where id=?", others));
    }
}
