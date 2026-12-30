package cn.linli;

import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.util.*;

@RestController
@RequestMapping("/api/v1/tickets")
class TicketController extends Business {
    TicketController(Db db, Clock clock) {
        super(db, clock);
    }

    @PostMapping
    @Transactional
    ResponseEntity<Api> submit(
            @RequestBody Input in, @RequestHeader("Idempotency-Key") String key) {
        var s = submission("ticket", in, key);
        if (s.existing() != null) return s.result(s.existing());
        String kind = in.choice("kind", "REPAIR", "FEEDBACK");
        String category = db.category(in, kind);
        boolean repair = kind.equals("REPAIR");
        String location = repair ? in.text("location", 120) : null;
        String phone = repair || in.optional("phone", 11) != null ? in.phone("phone") : null;
        long id =
                db.insert(
                        """
insert into ticket(kind,resident_id,category_id,category_name,title,description,location,phone,request_id,request_digest)
values(?,?,?,?,?,?,?,?,?,?)
""",
                        kind,
                        s.uid(),
                        in.id("categoryId"),
                        category,
                        in.text("title", 100),
                        in.text("description", 2000),
                        location,
                        phone,
                        key,
                        s.digest());
        event("TICKET", id, "SUBMIT", null, "PENDING", null);
        return s.result(id);
    }

    void present(Row r, User u) {
        clean(r);
        r.put("ticketNo", ("REPAIR".equals(r.str("kind")) ? "BX-" : "FK-") + r.id());
        if ("REPAIR".equals(r.str("kind"))) {
            boolean open = Set.of("PROCESSING", "PENDING").contains(r.str("status"));
            var t = now();
            r.put("overdue", open && !r.time("createdAt").plusHours(24).isAfter(t));
            if (!r.containsKey("reminders")) {
                Row count =
                        db.one(
                                "select count(*) as reminders,max(created_at) as latest from"
                                    + " ticket_reminder where ticket_id=?",
                                r.id());
                r.put("reminders", count.num("reminders"));
                r.put(
                        "canRemind",
                        !u.staff()
                                && open
                                && !r.time("createdAt").plusHours(2).isAfter(t)
                                && (count.get("latest") == null
                                        || !count.time("latest").plusHours(12).isAfter(t)));
            }
        }
        if (!u.staff()) {
            r.remove("acceptedBy");
            r.remove("finishedBy");
        }
    }

    @GetMapping
    Api list(@RequestParam Map<String, String> q) {
        User u = viewer();
        var query =
                db.query(
                        "select id,title,kind,category_id,category_name,created_at,status,version,"
                            + " (select count(*) from ticket_reminder m where"
                            + " m.ticket_id=ticket.id) as reminders from ticket where 1=1");
        if (!u.staff()) query.and("resident_id=?", u.id());
        if ("1".equals(q.get("overdue")))
            query.and(
                    "kind='REPAIR' and status in ('PENDING','PROCESSING') and created_at<=?",
                    now().minusHours(24));
        String keyword = q.getOrDefault("keyword", "").strip();
        if (keyword.matches("(BX|FK)-[0-9]+"))
            query.and(
                    "kind=? and id=?",
                    keyword.startsWith("BX") ? "REPAIR" : "FEEDBACK",
                    keyword.substring(3));
        else query.search(q, "title");
        Page p =
                query.eq(q, "kind", "kind")
                        .eq(q, "status", "status")
                        .eq(q, "categoryId", "category_id")
                        .dates(q, "created_at")
                        .page(q, "created_at desc,id desc");
        p.records().forEach(r -> present(r, u));
        return Api.ok(p);
    }

    @GetMapping("/{id}")
    Api detail(@PathVariable long id) {
        var u = viewer();
        var r = db.one("select * from ticket where id=?", id);
        if (!u.staff()) r.owner("residentId", u.id());
        present(r, u);
        r.put("history", db.history("TICKET", id, u.staff()));
        r.put(
                "review",
                db.find(
                        "select score,comment,created_at from repair_review where ticket_id=?",
                        id));
        r.put(
                "allowedActions",
                switch (r.str("status")) {
                    case "PENDING" -> u.staff() ? List.of("accept", "return") : List.of("cancel");
                    case "PROCESSING" -> u.staff() ? List.of("progress", "complete") : List.of();
                    case "COMPLETED" ->
                            !u.staff() && "REPAIR".equals(r.str("kind")) && r.get("review") == null
                                    ? List.of("review")
                                    : List.of();
                    default -> List.of();
                });
        return Api.ok(r);
    }

    @PostMapping("/{id}/remind")
    @Transactional
    Api remind(@PathVariable long id) {
        User u = resident();
        var r = db.lock("ticket", id);
        r.owner("residentId", u.id());
        present(r, u);
        if (!r.flag("canRemind"))
            throw new Problem(409, "REMIND_LIMIT", "提交满 2 小时可催办，之后每 12 小时可催办一次");
        db.exec("insert into ticket_reminder(ticket_id,created_at) values(?,?)", id, now());
        event("TICKET", id, "REMIND", r.str("status"), r.str("status"), null);
        return detail(id);
    }

    @PostMapping("/{id}/{action}")
    @Transactional
    Api handle(@PathVariable long id, @PathVariable String action, @RequestBody Input in) {
        var u = Set.of("cancel", "review").contains(action) ? resident() : staff();
        Row r = db.lock("ticket", id);
        if (!u.staff()) r.owner("residentId", u.id());
        String old = r.str("status"), next = old, note = null;
        if (!"review".equals(action)) in.version(r);
        switch (action) {
            case "accept" -> {
                r.status("PENDING");
                next = "PROCESSING";
                db.exec(
                        "update ticket set accepted_by=?,accepted_at=? where id=?",
                        u.id(),
                        now(),
                        id);
            }
            case "cancel" -> {
                r.status("PENDING");
                next = "CANCELLED";
            }
            case "return" -> {
                r.status("PENDING");
                next = "RETURNED";
                note = in.text("note", 1000);
            }
            case "progress", "complete" -> {
                r.status("PROCESSING");
                note = in.text("note", 1000);
                if (action.equals("complete")) next = "COMPLETED";
            }
            case "review" -> {
                r.status("COMPLETED");
                if (!r.str("kind").equals("REPAIR")) throw Problem.conflict();
                db.exec(
                        "insert into repair_review(ticket_id,score,comment) values(?,?,?)",
                        id,
                        in.number("score", 1, 5),
                        in.optional("comment", 300));
            }
            default -> throw Problem.missing();
        }
        if (Set.of("cancel", "return", "complete").contains(action))
            db.exec(
                    "update ticket set result=?,finished_by=?,finished_at=? where id=?",
                    note,
                    u.id(),
                    now(),
                    id);
        db.exec("update ticket set status=?,version=version+1 where id=?", next, id);
        event("TICKET", id, action.toUpperCase(Locale.ROOT), old, next, note);
        return detail(id);
    }
}
