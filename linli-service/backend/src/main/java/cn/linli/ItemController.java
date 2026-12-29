package cn.linli;

import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.util.*;

@RestController
@RequestMapping("/api/v1")
class ItemController extends Business {
    ItemController(Db db, Clock clock) {
        super(db, clock);
    }

    @PostMapping("/items")
    @Transactional
    ResponseEntity<Api> add(@RequestBody Input in, @RequestHeader("Idempotency-Key") String key) {
        var s = submission("idle_item", in, key);
        if (s.existing() != null) return s.result(s.existing());
        long id =
                db.insert(
                        """
insert into idle_item(owner_id,category_id,category_name,name,condition_text,description,request_id,request_digest)
values(?,?,?,?,?,?,?,?)
""",
                        s.uid(),
                        in.id("categoryId"),
                        db.category(in, "ITEM"),
                        in.text("name", 80),
                        in.text("conditionText", 80),
                        in.text("description", 2000),
                        key,
                        s.digest());
        event("ITEM", id, "SUBMIT", null, "PENDING", null);
        return s.result(id);
    }

    @GetMapping("/items")
    Api items(@RequestParam Map<String, String> q) {
        return items(q, false);
    }

    @GetMapping("/me/items")
    Api mine(@RequestParam Map<String, String> q) {
        resident();
        return items(q, true);
    }

    private Api items(Map<String, String> q, boolean mine) {
        User u = viewer();
        var query =
                db.query(
                        """
select i.id,i.name,i.category_id,i.category_name,i.condition_text,i.version,i.status,i.created_at,u.name as owner_name
from idle_item i join sys_user u on u.id=i.owner_id where 1=1
""");
        if (mine) query.and("i.owner_id=?", u.id());
        else if (!u.staff()) query.and("i.status='LISTED'");
        return Api.ok(
                query.search(q, "i.name")
                        .eq(q, "categoryId", "i.category_id")
                        .eq(q, "status", "i.status")
                        .page(q, "i.id desc"));
    }

    @GetMapping("/items/{id}")
    Api detail(@PathVariable long id) {
        var u = viewer();
        var item =
                db.one(
                        "select i.*,u.name as owner_name from idle_item i join sys_user u on"
                            + " u.id=i.owner_id where i.id=?",
                        id);
        boolean owner = item.num("ownerId") == u.id();
        if (!owner && !u.staff()) {
            if (!"LISTED".equals(item.str("status"))) throw Problem.missing();
            item.remove("reviewNote");
            item.remove("reviewedAt");
            item.remove("ownerId");
            item.put(
                    "intent",
                    db.find(
                            "select id,status,message,version from item_intent where item_id=? and"
                                + " applicant_id=?",
                            id,
                            u.id()));
        } else item.put("history", db.history("ITEM", id, u.staff()));
        if (!u.staff()) item.remove("reviewerId");
        clean(item);
        item.put("mine", owner);
        return Api.ok(item);
    }

    @GetMapping("/me/intents")
    Api requests(@RequestParam Map<String, String> q) {
        return Api.ok(
                db.query(
                                """
select t.id,t.item_id,t.applied_at,t.status,t.version,t.message,i.name,i.status as item_status,i.offline_reason,
case when t.status='SELECTED' and i.status='RESERVED' then u.phone end as contact
from item_intent t join idle_item i on i.id=t.item_id join sys_user u on u.id=i.owner_id
where t.applicant_id=?
""",
                                resident().id())
                        .page(q, "t.applied_at desc,t.id desc"));
    }

    @GetMapping("/items/{id}/intents")
    Api applicants(@PathVariable long id, @RequestParam Map<String, String> q) {
        long uid = resident().id();
        db.one("select owner_id from idle_item where id=?", id).owner("ownerId", uid);
        return Api.ok(
                db.query(
                                """
select t.id,t.applied_at,t.status,t.message,u.name,
case when t.status='SELECTED' and i.status='RESERVED' then u.phone end as contact
from item_intent t join sys_user u on t.applicant_id=u.id join idle_item i on i.id=t.item_id
where t.item_id=?
""",
                                id)
                        .page(
                                q,
                                "case when t.status='SELECTED' then 0 else 1"
                                    + " end,t.applied_at,t.id"));
    }

    @PostMapping("/items/{id}/intents")
    @Transactional
    Api apply(@PathVariable long id, @RequestBody Input in) {
        long uid = resident().id();
        Row item = db.lock("idle_item", id);
        item.status("LISTED");
        if (uid == item.num("ownerId")) throw Problem.denied();
        Row prior =
                db.find("select * from item_intent where item_id=? and applicant_id=?", id, uid);
        long tid;
        if (prior == null)
            tid =
                    db.insert(
                            "insert into"
                                + " item_intent(item_id,applicant_id,message,status,applied_at)"
                                + " values(?,?,?,'PENDING',?)",
                            id,
                            uid,
                            in.optional("message", 200),
                            now());
        else {
            prior.status("WITHDRAWN");
            tid = prior.id();
            db.exec(
                    "update item_intent set"
                        + " message=?,status='PENDING',applied_at=?,version=version+1 where id=?",
                    in.optional("message", 200),
                    now(),
                    tid);
        }
        event("INTENT", tid, "APPLY", prior == null ? null : "WITHDRAWN", "PENDING", null);
        return Api.ok(Map.of("id", Long.toString(tid), "status", "PENDING"));
    }

    @PostMapping("/items/{id}/intents/me/withdraw")
    @Transactional
    Api withdraw(@PathVariable long id, @RequestBody Input in) {
        long uid = resident().id();
        db.lock("idle_item", id).status("LISTED");
        Row intent =
                db.one("select * from item_intent where item_id=? and applicant_id=?", id, uid);
        in.version(intent);
        intent.status("PENDING");
        db.exec(
                "update item_intent set status='WITHDRAWN',version=version+1 where id=?",
                intent.id());
        event("INTENT", intent.id(), "WITHDRAW", "PENDING", "WITHDRAWN", null);
        return detail(id);
    }

    private void resolve(long id, Long selected) {
        for (Row row :
                db.list(
                        "select id,status from item_intent where item_id=? and status in"
                            + " ('PENDING','SELECTED') order by id",
                        id)) {
            boolean chosen = selected != null && row.id() == selected;
            String next = selected == null ? "CLOSED" : chosen ? "SELECTED" : "NOT_SELECTED";
            if (chosen) db.exec("update item_intent set selected_at=? where id=?", now(), row.id());
            db.exec("update item_intent set status=?,version=version+1 where id=?", next, row.id());
            event("INTENT", row.id(), "RESOLVE", row.str("status"), next, null);
        }
    }

    @PostMapping("/items/{id}/{action}")
    @Transactional
    Api handle(@PathVariable long id, @PathVariable String action, @RequestBody Input in) {
        User u =
                switch (action) {
                    case "review" -> staff();
                    case "offline" -> viewer();
                    default -> resident();
                };
        var item = db.lock("idle_item", id);
        if (!u.staff()) item.owner("ownerId", u.id());
        in.version(item);
        String next, note = null;
        switch (action) {
            case "review" -> {
                item.status("PENDING");
                boolean pass = in.choice("decision", "APPROVE", "REJECT").equals("APPROVE");
                next = pass ? "LISTED" : "REJECTED";
                note = pass ? null : in.text("note", 500);
                var t = now();
                db.exec(
                        "update idle_item set reviewer_id=?,reviewed_at=?,review_note=?,listed_at=?"
                            + " where id=?",
                        u.id(),
                        t,
                        note,
                        pass ? t : null,
                        id);
            }
            case "resubmit" -> {
                item.status("REJECTED");
                next = "PENDING";
                db.exec(
                        """
update idle_item set category_id=?,category_name=?,name=?,condition_text=?,description=?,
reviewer_id=null,reviewed_at=null,review_note=null where id=?
""",
                        in.id("categoryId"),
                        db.category(in, "ITEM"),
                        in.text("name", 80),
                        in.text("conditionText", 80),
                        in.text("description", 2000),
                        id);
            }
            case "select" -> {
                item.status("LISTED");
                long chosen = in.id("intentId");
                db.one("select status from item_intent where id=? and item_id=?", chosen, id)
                        .status("PENDING");
                resolve(id, chosen);
                next = "RESERVED";
            }
            case "complete" -> {
                item.status("RESERVED");
                next = "COMPLETED";
                db.exec("update idle_item set completed_at=? where id=?", now(), id);
            }
            case "offline" -> {
                if (u.staff()) {
                    item.status("LISTED", "RESERVED");
                    note = in.text("reason", 500);
                } else item.status("PENDING", "LISTED");
                next = "OFFLINE";
                resolve(id, null);
                db.exec("update idle_item set offline_reason=? where id=?", note, id);
            }
            default -> throw Problem.missing();
        }
        db.exec("update idle_item set status=?,version=version+1 where id=?", next, id);
        event("ITEM", id, action.toUpperCase(Locale.ROOT), item.str("status"), next, note);
        return detail(id);
    }
}
