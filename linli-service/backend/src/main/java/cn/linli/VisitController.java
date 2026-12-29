package cn.linli;

import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.*;
import java.util.*;

@RestController
@RequestMapping("/api/v1/visits")
class VisitController extends Business {
    VisitController(Db db, Clock clock) {
        super(db, clock);
    }

    static final String DISPLAY =
            """
            case when status='PENDING' and start_at<=? then 'EXPIRED'
                 when status='APPROVED' and end_at<=? then 'ENDED'
                 else status end
            """;

    @PostMapping
    @Transactional
    ResponseEntity<Api> add(@RequestBody Input in, @RequestHeader("Idempotency-Key") String key) {
        var s = submission("visit", in, key);
        if (s.existing() != null) return s.result(s.existing());
        var start = in.time("startAt");
        var end = in.time("endAt");
        if (!start.isAfter(now()) || !end.isAfter(start))
            throw new Problem(400, "INVALID_TIME", "请填写未来的有效来访时段");
        var home =
                db.one(
                        """
select h.id,concat(b.name,' ',h.room_no) as address from sys_user u join house h on h.id=u.house_id
join building b on b.id=h.building_id where u.id=? and h.enabled=true and b.enabled=true
""",
                        s.uid());
        long id =
                db.insert(
                        """
insert into visit(resident_id,house_id,address_snapshot,visitor_name,visitor_phone,start_at,end_at,purpose,request_id,request_digest)
values(?,?,?,?,?,?,?,?,?,?)
""",
                        s.uid(),
                        home.id(),
                        home.str("address"),
                        in.text("visitorName", 40),
                        in.phone("visitorPhone"),
                        start,
                        end,
                        in.text("purpose", 200),
                        key,
                        s.digest());
        event("VISIT", id, "SUBMIT", null, "PENDING", null);
        return s.result(id);
    }

    @GetMapping
    Api list(@RequestParam Map<String, String> q) {
        var u = viewer();
        var t = now();
        var query =
                db.query(
                        "select"
                            + " id,visitor_name,visitor_phone,start_at,end_at,status,version,address_snapshot,"
                                + DISPLAY
                                + " as display_status from visit where 1=1",
                        t,
                        t);
        if (!u.staff()) query.and("resident_id=?", u.id());
        String status = q.getOrDefault("displayStatus", q.get("status"));
        if (status != null && !status.isBlank()) query.and(DISPLAY + "=?", t, t, status);
        Page p =
                query.search(q, "visitor_name")
                        .dates(q, "start_at")
                        .page(q, "startAt,asc".equals(q.get("sort")) ? "start_at,id" : "id desc");
        p.records().forEach(r -> r.mask("visitorPhone"));
        return Api.ok(p);
    }

    @GetMapping("/{id}")
    Api detail(@PathVariable long id) {
        var u = viewer();
        var t = now();
        var r =
                db.one(
                        "select v.*," + DISPLAY + " as display_status from visit v where id=?",
                        t,
                        t,
                        id);
        if (!u.staff()) {
            r.owner("residentId", u.id());
            r.remove("reviewerId");
        }
        clean(r);
        r.put("history", db.history("VISIT", id, u.staff()));
        boolean early = t.isBefore(r.time("startAt"));
        r.put(
                "allowedActions",
                !early
                        ? List.of()
                        : u.staff()
                                ? ("PENDING".equals(r.str("status"))
                                        ? List.of("review")
                                        : List.of())
                                : (Set.of("PENDING", "APPROVED").contains(r.str("status"))
                                        ? List.of("cancel")
                                        : List.of()));
        return Api.ok(r);
    }

    @PostMapping("/{id}/{action}")
    @Transactional
    Api action(@PathVariable long id, @PathVariable String action, @RequestBody Input in) {
        boolean cancel = action.equals("cancel");
        var u = cancel ? resident() : staff();
        var r = db.lock("visit", id);
        if (cancel) r.owner("residentId", u.id());
        in.version(r);
        requireBefore(r.time("startAt"));
        String next, note = null;
        if (cancel) {
            r.status("PENDING", "APPROVED");
            next = "CANCELLED";
            db.exec(
                    "update visit set status=?,version=version+1,cancelled_at=? where id=?",
                    next,
                    now(),
                    id);
        } else {
            if (!action.equals("review")) throw Problem.missing();
            r.status("PENDING");
            boolean pass = in.choice("decision", "APPROVE", "REJECT").equals("APPROVE");
            next = pass ? "APPROVED" : "REJECTED";
            note = pass ? in.optional("note", 500) : in.text("note", 500);
            db.exec(
                    "update visit set"
                        + " status=?,version=version+1,reviewer_id=?,reviewed_at=?,review_note=?"
                        + " where id=?",
                    next,
                    u.id(),
                    now(),
                    note,
                    id);
        }
        event("VISIT", id, action.toUpperCase(Locale.ROOT), r.str("status"), next, note);
        return detail(id);
    }
}
