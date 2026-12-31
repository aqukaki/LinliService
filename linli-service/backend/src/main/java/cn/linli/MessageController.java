package cn.linli;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.util.*;

record Change(String type, long id, String action, String state, long actor, String role) {}

@Component
class MessageDelivery {
    private final Db db;

    MessageDelivery(Db db) {
        this.db = db;
    }

    private void send(long user, String text, String link) {
        db.exec(
                "insert into notification(recipient_id,category,summary,link) values(?,?,?,?)",
                user,
                link.startsWith("/r/mine") ? "业务" : "邻里",
                text,
                link);
    }

    private void group(String role, String text, String link) {
        db.exec(
                """
                insert into notification(recipient_id,category,summary,link)
                select u.id,?,?,? from sys_user u join sys_role r on u.role_id=r.id
                where r.code=? and u.status='ACTIVE'
                """,
                role.equals("RESIDENT") ? "社区" : "待办",
                text,
                link,
                role);
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void deliver(Change c) {
        long id = c.id();
        String a = c.action(), suffix = "?id=" + id;
        boolean staff = c.role().equals("STAFF");
        switch (c.type()) {
            case "TICKET" -> {
                Row r = db.one("select kind,resident_id from ticket where id=?", id);
                boolean repair = r.str("kind").equals("REPAIR");
                String path = (repair ? "repairs" : "feedback") + suffix;
                String label = repair ? "报修 BX-" + id : "反馈 FK-" + id;
                if (staff)
                    send(
                            r.num("residentId"),
                            label
                                    + switch (a) {
                                        case "ACCEPT" -> " 已受理";
                                        case "RETURN" -> " 已退回";
                                        case "COMPLETE" -> " 已办结";
                                        default -> " 有新进展";
                                    },
                            "/r/mine/" + path);
                else if (a.equals("SUBMIT") || a.equals("REMIND"))
                    group(
                            "STAFF",
                            label + (a.equals("REMIND") ? " 收到催办" : " 等待受理"),
                            "/s/tasks/" + path);
            }
            case "VISIT" -> {
                if (staff)
                    send(
                            db.count("select resident_id from visit where id=?", id),
                            "访客预约" + ("APPROVED".equals(c.state()) ? "已通过" : "已驳回"),
                            "/r/mine/visits" + suffix);
                else if (a.equals("SUBMIT")) group("STAFF", "有新的访客预约", "/s/tasks/visits" + suffix);
            }
            case "NOTICE" -> {
                if (a.equals("PUBLISH")) group("RESIDENT", "社区发布了新公告", "/r/notices" + suffix);
            }
            case "ACCOUNT" -> {
                if (a.equals("REGISTER")) group("ADMIN", "有新的居民登记待核对", "/a/users?status=PENDING");
            }
            case "ITEM" -> {
                if (staff)
                    send(
                            db.count("select owner_id from idle_item where id=?", id),
                            "闲置物品"
                                    + switch (c.state()) {
                                        case "LISTED" -> "已上架";
                                        case "REJECTED" -> "已驳回";
                                        default -> "已下架";
                                    },
                            "/r/mine/mine" + suffix);
                else if ("PENDING".equals(c.state()))
                    group("STAFF", "有新的物品待审核", "/s/items" + suffix);
            }
            case "INTENT" -> {
                Row r =
                        db.one(
                                "select i.owner_id,t.item_id,t.applicant_id from item_intent t join"
                                    + " idle_item i on i.id=t.item_id where t.id=?",
                                id);
                if (a.equals("APPLY"))
                    send(r.num("ownerId"), "闲置物品收到新意向", "/r/mine/mine?id=" + r.num("itemId"));
                if (a.equals("RESOLVE"))
                    send(
                            r.num("applicantId"),
                            "您的物品意向" + ("SELECTED".equals(c.state()) ? "已中选" : "有新结果"),
                            "/r/mine/intents");
            }
            case "ENROLLMENT" -> {
                Row r = db.one("select activity_id,resident_id from enrollment where id=?", id);
                send(
                        r.num("residentId"),
                        switch (a) {
                            case "CANCEL" -> "报名的活动已取消";
                            case "CHECKIN" -> "活动签到成功";
                            case "WITHDRAW" -> "已取消报名";
                            default -> "活动报名成功";
                        },
                        "/r/neighbors/activities?id=" + r.num("activityId"));
            }
            case "POST" -> {
                Row p = db.one("select kind,resident_id from community_post where id=?", id);
                boolean help = p.str("kind").equals("HELP");
                String name = help ? "邻里互助" : "失物招领";
                String path = (help ? "help" : "lost") + suffix;
                if ("PENDING".equals(c.state())) group("STAFF", name + "有新发布待审核", "/s/" + path);
                if (c.actor() != p.num("residentId"))
                    send(
                            p.num("residentId"),
                            name
                                    + switch (a) {
                                        case "APPLY" -> "收到新申请";
                                        case "APPROVE" -> "已通过审核";
                                        case "REJECT" -> "未通过审核";
                                        default -> "进度已更新";
                                    },
                            "/r/" + path);
                if (Set.of("SELECT", "CLOSE", "CONFIRM", "THANK").contains(a))
                    for (Row r :
                            db.list(
                                    "select resident_id,status from post_reply where post_id=?",
                                    id))
                        if (r.num("residentId") != c.actor()
                                && (a.equals("SELECT")
                                        || r.str("status").equals("SELECTED")
                                        || r.str("status").equals("CLOSED")))
                            send(r.num("residentId"), name + "申请有新进展", "/r/" + path);
            }
            case "BOOKING" ->
                    send(
                            c.actor(),
                            a.equals("BOOK") ? "设施预约成功" : "已取消设施预约",
                            "/r/facilities?mine=1");
        }
    }
}

@Component
class ActivityReminder extends Business {
    ActivityReminder(Db db, Clock clock) {
        super(db, clock);
    }

    // In this single-instance deployment the scheduler runs on one thread.
    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 60000, initialDelay = 10000)
    @Transactional
    public void upcoming() {
        var t = now();
        for (Row r :
                db.list(
                        """
select e.resident_id,a.id from activity a join enrollment e on e.activity_id=a.id
join sys_user u on e.resident_id=u.id where a.status='PUBLISHED' and e.status='REGISTERED'
and a.start_at>? and a.start_at<=? and u.status='ACTIVE'
""",
                        t,
                        t.plusDays(1))) {
            String link = "/r/neighbors/activities?id=" + r.id();
            String text = "已报名的活动将在 24 小时内开始";
            if (db.count(
                            "select count(*) from notification where recipient_id=? and link=? and"
                                + " summary=?",
                            r.num("residentId"),
                            link,
                            text)
                    == 0)
                db.exec(
                        "insert into notification(recipient_id,category,summary,link)"
                            + " values(?,'邻里',?,?)",
                        r.num("residentId"),
                        text,
                        link);
        }
    }
}

@RestController
@RequestMapping("/api/v1/messages")
class MessageController extends Business {
    MessageController(Db db, Clock clock) {
        super(db, clock);
    }

    @GetMapping
    Api messages(@RequestParam Map<String, String> q) {
        var query =
                db.query(
                                "select id,category,summary,link,read_at,created_at from"
                                    + " notification where recipient_id=?",
                                User.me().id())
                        .eq(q, "category", "category");
        if ("1".equals(q.get("unread"))) query.and("read_at is null");
        return Api.ok(query.page(q, "id desc"));
    }

    @GetMapping("/count")
    Api count() {
        return Api.ok(
                db.count(
                        "select count(*) from notification where recipient_id=? and read_at is"
                            + " null",
                        User.me().id()));
    }

    @PostMapping("/read")
    Api read(@RequestBody Input in) {
        if ("all".equals(in.get("scope")))
            db.exec(
                    "update notification set read_at=? where recipient_id=? and read_at is null",
                    now(),
                    User.me().id());
        else
            db.exec(
                    "update notification set read_at=? where id=? and recipient_id=? and read_at is"
                        + " null",
                    now(),
                    in.id("id"),
                    User.me().id());
        return count();
    }

    @DeleteMapping("/{id}")
    @Transactional
    Api remove(@PathVariable long id) {
        long me = User.me().id();
        Row r = db.one("select id,read_at from notification where id=? and recipient_id=?", id, me);
        if (r.str("readAt") == null) throw new Problem(409, "MESSAGE_UNREAD", "仅可删除已读消息");
        db.exec("delete from notification where id=? and recipient_id=? and read_at is not null", id, me);
        return count();
    }

    @DeleteMapping("/read")
    @Transactional
    Api removeRead() {
        db.exec("delete from notification where recipient_id=? and read_at is not null", User.me().id());
        return count();
    }
}
