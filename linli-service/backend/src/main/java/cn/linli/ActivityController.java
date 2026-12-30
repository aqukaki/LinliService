package cn.linli;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.*;
import java.util.*;

@RestController
@RequestMapping("/api/v1")
class ActivityController extends Business {
    ActivityController(Db db, Clock clock) {
        super(db, clock);
    }

    private Db.Query activities() {
        var u = viewer();
        var query =
                db.query(
                        """
select a.*,e.status as enrollment_status,e.version as enrollment_version,
(select count(*) from enrollment x where x.activity_id=a.id and x.status='REGISTERED') as enrolled
from activity a left join enrollment e on e.activity_id=a.id and e.resident_id=? where 1=1
""",
                        u.id());
        if (!u.staff())
            query.and("(a.status='PUBLISHED' or (a.status='CANCELLED' and e.id is not null))");
        return query;
    }

    void phase(Row r) {
        var t = now();
        long remaining = r.num("capacity") - r.num("enrolled");
        String stage =
                !"PUBLISHED".equals(r.str("status"))
                        ? r.str("status")
                        : !t.isBefore(r.time("endAt"))
                                ? "ENDED"
                                : !t.isBefore(r.time("startAt"))
                                        ? "ONGOING"
                                        : !t.isBefore(r.time("deadline"))
                                                ? "CLOSED"
                                                : remaining <= 0 ? "FULL" : "OPEN";
        r.put("phase", stage);
        r.put("remaining", remaining);
        r.put("canCancel", t.isBefore(r.time("startAt")) && "PUBLISHED".equals(r.str("status")));
    }

    @GetMapping("/activities")
    Api list(@RequestParam Map<String, String> q) {
        var page =
                activities()
                        .eq(q, "status", "a.status")
                        .search(q, "a.title")
                        .dates(q, "a.start_at")
                        .page(q, "a.id desc");
        page.records().forEach(this::phase);
        return Api.ok(page);
    }

    @GetMapping("/activities/{id}")
    Api detail(@PathVariable long id) {
        var query = activities().and("a.id=?", id);
        var r = db.one(query.sql, query.args.toArray());
        phase(r);
        r.put(
                "attendance",
                db.one(
                        """
select count(*) as checked,count(v.score) as reviews,avg(v.score) as score
from activity_checkin c join enrollment e on e.id=c.enrollment_id
left join activity_review v on v.enrollment_id=c.enrollment_id where e.activity_id=?
""",
                        id));
        if (!viewer().staff())
            r.put(
                    "checkin",
                    db.find(
                            """
select c.checked_at,v.score,v.comment from enrollment e join activity_checkin c on c.enrollment_id=e.id
left join activity_review v on v.enrollment_id=e.id where e.activity_id=? and e.resident_id=?
""",
                            id,
                            User.me().id()));
        return Api.ok(r);
    }

    void validate(Input in) {
        var start = in.time("startAt");
        if (!in.time("deadline").isAfter(now())
                || in.time("deadline").isAfter(start)
                || !start.isBefore(in.time("endAt")))
            throw new Problem(400, "INVALID_TIME", "请检查报名截止、开始和结束时间");
    }

    @PostMapping("/activities")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Api add(@RequestBody Input in) {
        var u = staff();
        validate(in);
        long id =
                db.insert(
                        """
insert into activity(author_id,title,description,location,capacity,deadline,start_at,end_at)
values(?,?,?,?,?,?,?,?)
""",
                        u.id(),
                        in.text("title", 100),
                        in.text("description", 2000),
                        in.text("location", 120),
                        in.number("capacity", 1, Integer.MAX_VALUE),
                        in.time("deadline"),
                        in.time("startAt"),
                        in.time("endAt"));
        event("ACTIVITY", id, "CREATE", null, "DRAFT", null);
        return detail(id);
    }

    @PatchMapping("/activities/{id}")
    @Transactional
    Api edit(@PathVariable long id, @RequestBody Input in) {
        staff();
        var a = db.lock("activity", id);
        in.version(a);
        a.status("DRAFT");
        validate(in);
        db.exec(
                "update activity set"
                    + " title=?,description=?,location=?,capacity=?,deadline=?,start_at=?,end_at=?,version=version+1"
                    + " where id=?",
                in.text("title", 100),
                in.text("description", 2000),
                in.text("location", 120),
                in.number("capacity", 1, Integer.MAX_VALUE),
                in.time("deadline"),
                in.time("startAt"),
                in.time("endAt"),
                id);
        event("ACTIVITY", id, "EDIT", "DRAFT", "DRAFT", null);
        return detail(id);
    }

    @PostMapping("/activities/{id}/publish")
    @Transactional
    Api publish(@PathVariable long id, @RequestBody Input in) {
        staff();
        var a = db.lock("activity", id);
        in.version(a);
        a.status("DRAFT");
        requireBefore(a.time("deadline"));
        db.exec(
                "update activity set status='PUBLISHED',published_at=?,version=version+1 where"
                        + " id=?",
                now(),
                id);
        event("ACTIVITY", id, "PUBLISH", "DRAFT", "PUBLISHED", null);
        return detail(id);
    }

    @PostMapping("/activities/{id}/cancel")
    @Transactional
    Api cancel(@PathVariable long id, @RequestBody Input in) {
        staff();
        var a = db.lock("activity", id);
        in.version(a);
        a.status("PUBLISHED");
        requireBefore(a.time("startAt"));
        String reason = in.text("reason", 500);
        db.exec(
                "update activity set status='CANCELLED',cancel_reason=?,version=version+1 where"
                        + " id=?",
                reason,
                id);
        for (Row e :
                db.list(
                        "select id from enrollment where activity_id=? and status='REGISTERED'",
                        id))
            event("ENROLLMENT", e.id(), "CANCEL", "REGISTERED", "CANCELLED_BY_EVENT", reason);
        db.exec(
                "update enrollment set status='CANCELLED_BY_EVENT',version=version+1,cancelled_at=?"
                        + " where activity_id=? and status='REGISTERED'",
                now(),
                id);
        event("ACTIVITY", id, "CANCEL", "PUBLISHED", "CANCELLED", reason);
        return detail(id);
    }

    @PostMapping("/activities/{id}/enrollments")
    @Transactional
    Api enroll(@PathVariable long id) {
        long uid = resident().id();
        // Every change to the roster locks this activity first, including withdrawal.
        var a = db.lock("activity", id);
        a.status("PUBLISHED");
        requireBefore(a.time("deadline"));
        var prior =
                db.find("select * from enrollment where activity_id=? and resident_id=?", id, uid);
        if (prior != null) prior.status("CANCELLED_BY_USER");
        if (db.count(
                        "select count(*) from enrollment where activity_id=? and"
                                + " status='REGISTERED'",
                        id)
                >= a.num("capacity")) throw new Problem(409, "FULL", "活动名额已满");
        long eid;
        if (prior == null)
            eid =
                    db.insert(
                            "insert into enrollment(activity_id,resident_id,status,registered_at)"
                                    + " values(?,?,'REGISTERED',?)",
                            id,
                            uid,
                            now());
        else {
            eid = prior.id();
            db.exec(
                    "update enrollment set"
                        + " status='REGISTERED',registered_at=?,cancelled_at=null,version=version+1"
                        + " where id=?",
                    now(),
                    eid);
        }
        event(
                "ENROLLMENT",
                eid,
                "ENROLL",
                prior == null ? null : prior.str("status"),
                "REGISTERED",
                null);
        return Api.ok(db.lock("enrollment", eid));
    }

    @PostMapping("/activities/{id}/enrollments/me/cancel")
    @Transactional
    Api withdraw(@PathVariable long id, @RequestBody Input in) {
        long uid = resident().id();
        var a = db.lock("activity", id);
        a.status("PUBLISHED");
        requireBefore(a.time("deadline"));
        var e = db.one("select * from enrollment where activity_id=? and resident_id=?", id, uid);
        in.version(e);
        e.status("REGISTERED");
        db.exec(
                "update enrollment set status='CANCELLED_BY_USER',cancelled_at=?,version=version+1"
                        + " where id=?",
                now(),
                e.id());
        event("ENROLLMENT", e.id(), "WITHDRAW", "REGISTERED", "CANCELLED_BY_USER", null);
        return detail(id);
    }

    @PostMapping("/activities/{id}/checkin")
    @Transactional
    Api checkin(@PathVariable long id, @RequestBody Input in) {
        long uid = staff().id();
        Row a = db.lock("activity", id);
        a.status("PUBLISHED");
        var t = now();
        if (t.isBefore(a.time("startAt")) || !t.isBefore(a.time("endAt"))) throw Problem.conflict();
        Row e =
                db.one(
                        "select id,status from enrollment where id=? and activity_id=?",
                        in.id("enrollmentId"),
                        id);
        e.status("REGISTERED");
        db.exec(
                "insert into activity_checkin(enrollment_id,staff_id,checked_at) values(?,?,?)",
                e.id(),
                uid,
                t);
        event("ENROLLMENT", e.id(), "CHECKIN", "REGISTERED", "REGISTERED", null);
        return Api.ok(e.id());
    }

    @PostMapping("/activities/{id}/review")
    @Transactional
    Api review(@PathVariable long id, @RequestBody Input in) {
        long uid = resident().id();
        Row a = db.lock("activity", id);
        a.status("PUBLISHED");
        if (now().isBefore(a.time("endAt"))) throw Problem.conflict();
        Row e =
                db.one(
                        "select e.id from enrollment e join activity_checkin c on"
                            + " e.id=c.enrollment_id where e.activity_id=? and e.resident_id=? and"
                            + " e.status='REGISTERED'",
                        id,
                        uid);
        db.exec(
                "insert into activity_review(enrollment_id,score,comment) values(?,?,?)",
                e.id(),
                in.number("score", 1, 5),
                in.optional("comment", 300));
        event("ACTIVITY", id, "REVIEW", "PUBLISHED", "PUBLISHED", null);
        return detail(id);
    }

    @GetMapping("/me/enrollments")
    Api mine(@RequestParam Map<String, String> q) {
        return Api.ok(
                db.query(
                                """
select e.*,a.title,a.start_at,a.location,a.cancel_reason from enrollment e join activity a on a.id=e.activity_id
where e.resident_id=?
""",
                                resident().id())
                        .page(q, "e.registered_at desc,e.id desc"));
    }

    @GetMapping("/activities/{id}/enrollments")
    Api roster(@PathVariable long id, @RequestParam Map<String, String> q) {
        staff();
        return Api.ok(
                db.query(
                                "select e.*,u.name,c.checked_at,v.score,v.comment from enrollment e"
                                    + " left join activity_checkin c on c.enrollment_id=e.id left"
                                    + " join activity_review v on v.enrollment_id=e.id join"
                                    + " sys_user u on u.id=e.resident_id where e.activity_id=?",
                                id)
                        .eq(q, "status", "e.status")
                        .page(q, "e.registered_at,e.id"));
    }
}
