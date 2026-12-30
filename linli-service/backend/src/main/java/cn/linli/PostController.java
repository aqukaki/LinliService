package cn.linli;

import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.util.*;

@RestController
@RequestMapping("/api/v1/posts")
class PostController extends Business {
    PostController(Db db, Clock clock) {
        super(db, clock);
    }

    @PostMapping
    @Transactional
    ResponseEntity<Api> create(
            @RequestBody Input in, @RequestHeader("Idempotency-Key") String key) {
        var s = submission("community_post", in, key);
        if (s.existing() != null) return s.result(s.existing());
        String kind = in.choice("kind", "HELP", "LOST", "FOUND");
        var time = kind.equals("HELP") ? null : in.time("happenedAt");
        if (time != null && time.isAfter(now())) throw Problem.invalid("happenedAt");
        long id =
                db.insert(
                        """
insert into community_post(resident_id,kind,title,description,location,category,happened_at,request_id,request_digest)
values(?,?,?,?,?,?,?,?,?)
""",
                        s.uid(),
                        kind,
                        in.text("title", 80),
                        in.text("description", 1000),
                        in.text("location", 100),
                        in.text("category", 30),
                        time,
                        s.key(),
                        s.digest());
        event("POST", id, "SUBMIT", null, "PENDING", null);
        return s.result(id);
    }

    @GetMapping
    Api list(@RequestParam Map<String, String> q) {
        User u = viewer();
        var query =
                db.query(
                        """
select p.id,p.title,p.kind,p.location,p.category,p.status,p.created_at,p.happened_at,
r.status as reply_status from community_post p left join post_reply r
on r.post_id=p.id and r.resident_id=? where 1=1
""",
                        u.id());
        query.and("help".equals(q.get("board")) ? "p.kind='HELP'" : "p.kind in ('FOUND','LOST')");
        if (!u.staff()) {
            switch (q.getOrDefault("scope", "")) {
                case "mine" -> query.and("p.resident_id=?", u.id());
                case "replies" -> query.and("r.id is not null");
                default -> query.and("p.status='OPEN'");
            }
        }
        return Api.ok(
                query.eq(q, "kind", "p.kind")
                        .eq(q, "status", "p.status")
                        .search(q, "p.title")
                        .page(q, "p.id desc"));
    }

    @GetMapping("/{id}")
    Api detail(@PathVariable long id) {
        User u = viewer();
        Row p = db.one("select * from community_post where id=?", id);
        boolean owner = p.num("residentId") == u.id();
        Row reply =
                db.find(
                        "select id,message,status from post_reply where post_id=? and"
                            + " resident_id=?",
                        id,
                        u.id());
        boolean partner = reply != null && reply.str("status").equals("SELECTED");
        if (!owner && !u.staff() && reply == null && !p.str("status").equals("OPEN"))
            throw Problem.missing();
        if (owner || u.staff())
            p.put(
                    "replies",
                    db.list(
                            """
select r.id,r.message,r.status,u.name from post_reply r join sys_user u on u.id=r.resident_id
where r.post_id=? order by r.id desc
""",
                            id));
        if (p.str("status").equals("MATCHED") && (owner || partner)) {
            Row other =
                    owner
                            ? db.one(
                                    "select resident_id from post_reply where id=?",
                                    p.num("selectedId"))
                            : p;
            p.put(
                    "phone",
                    db.one("select phone from sys_user where id=?", other.num("residentId"))
                            .str("phone"));
        }
        clean(p);
        p.remove("residentId");
        p.remove("selectedId");
        p.put("mine", owner);
        p.put("reply", reply);
        if (!owner && !partner && !u.staff()) p.remove("thanks");
        return Api.ok(p);
    }

    @PostMapping("/{id}/{action}")
    @Transactional
    Api act(@PathVariable long id, @PathVariable String action, @RequestBody Input in) {
        User u = viewer();
        Row p = db.lock("community_post", id);
        boolean owner = u.id() == p.num("residentId");
        String old = p.str("status"), next = old, reason = null;
        if (!Set.of("apply", "withdraw").contains(action)) in.version(p);
        switch (action) {
            case "approve", "reject" -> {
                staff();
                p.status("PENDING");
                if (action.equals("reject")) {
                    reason = in.text("reason", 500);
                    next = "REJECTED";
                } else next = "OPEN";
            }
            case "resubmit" -> {
                resident();
                p.owner("residentId", u.id());
                p.status("REJECTED");
                var time = p.str("kind").equals("HELP") ? null : in.time("happenedAt");
                if (time != null && time.isAfter(now())) throw Problem.invalid("happenedAt");
                db.exec(
                        "update community_post set"
                            + " title=?,description=?,category=?,location=?,happened_at=? where"
                            + " id=?",
                        in.text("title", 80),
                        in.text("description", 1000),
                        in.text("category", 30),
                        in.text("location", 100),
                        time,
                        id);
                next = "PENDING";
            }
            case "apply", "withdraw" -> {
                resident();
                p.status("OPEN");
                if (owner) throw Problem.denied();
                Row prior =
                        db.find(
                                "select * from post_reply where post_id=? and resident_id=?",
                                id,
                                u.id());
                if (action.equals("withdraw")) {
                    if (prior == null) throw Problem.missing();
                    prior.status("PENDING");
                    db.exec("update post_reply set status='WITHDRAWN' where id=?", prior.id());
                } else if (prior == null)
                    db.exec(
                            "insert into post_reply(post_id,resident_id,message) values(?,?,?)",
                            id,
                            u.id(),
                            in.text("message", 300));
                else {
                    prior.status("WITHDRAWN");
                    db.exec(
                            "update post_reply set status='PENDING',message=? where id=?",
                            in.text("message", 300),
                            prior.id());
                }
            }
            case "select" -> {
                resident();
                p.owner("residentId", u.id());
                p.status("OPEN");
                long chosen = in.id("replyId");
                db.one("select status from post_reply where post_id=? and id=?", id, chosen)
                        .status("PENDING");
                db.exec(
                        "update post_reply set status=case when id=? then 'SELECTED' else"
                            + " 'NOT_SELECTED' end where post_id=? and status='PENDING'",
                        chosen,
                        id);
                db.exec("update community_post set selected_id=? where id=?", chosen, id);
                next = "MATCHED";
            }
            case "confirm" -> {
                resident();
                p.status("MATCHED");
                if (!owner)
                    db.one("select resident_id from post_reply where id=?", p.num("selectedId"))
                            .owner("residentId", u.id());
                if (p.flag(owner ? "ownerDone" : "partnerDone")) throw Problem.conflict();
                db.exec(
                        owner
                                ? "update community_post set owner_done=true where id=?"
                                : "update community_post set partner_done=true where id=?",
                        id);
                if (p.flag(owner ? "partnerDone" : "ownerDone")) next = "COMPLETED";
            }
            case "thank" -> {
                resident();
                p.owner("residentId", u.id());
                p.status("COMPLETED");
                if (!p.str("kind").equals("HELP") || p.get("thanks") != null)
                    throw Problem.conflict();
                db.exec(
                        "update community_post set thanks=? where id=?",
                        in.text("thanks", 300),
                        id);
            }
            case "close" -> {
                if (u.staff()) {
                    p.status("OPEN", "MATCHED");
                    reason = in.text("reason", 500);
                } else {
                    p.owner("residentId", u.id());
                    p.status("PENDING", "OPEN", "REJECTED");
                }
                db.exec(
                        "update post_reply set status='CLOSED' where post_id=? and status in"
                                + " ('PENDING','SELECTED')",
                        id);
                next = "CLOSED";
            }
            default -> throw Problem.missing();
        }
        if (!Set.of("apply", "withdraw").contains(action))
            db.exec(
                    "update community_post set status=?,reason=?,version=version+1 where id=?",
                    next,
                    reason,
                    id);
        event("POST", id, action.toUpperCase(Locale.ROOT), old, next, reason);
        return detail(id);
    }
}
