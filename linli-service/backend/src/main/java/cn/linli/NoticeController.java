package cn.linli;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.util.*;

@RestController
@RequestMapping("/api/v1/notices")
class NoticeController extends Business {
    NoticeController(Db db, Clock clock) {
        super(db, clock);
    }

    @GetMapping
    Api list(@RequestParam Map<String, String> q) {
        boolean staff = viewer().staff();
        var query =
                db.query(
                        "select"
                            + " id,title,category_id,category_name,created_at,status,published_at,version"
                            + " from notice where status<>'DELETED'");
        if (!staff) query.and("status='PUBLISHED'");
        return Api.ok(
                query.search(q, "title")
                        .eq(q, "categoryId", "category_id")
                        .eq(q, "status", "status")
                        .dates(q, "published_at")
                        .page(q, staff ? "id desc" : "published_at desc,id desc"));
    }

    @GetMapping("/{id}")
    Api detail(@PathVariable long id) {
        return Api.ok(
                db.one(
                        "select * from notice where id=? and "
                                + (viewer().staff() ? "status<>'DELETED'" : "status='PUBLISHED'"),
                        id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Api add(@RequestBody Input in) {
        long author = staff().id();
        long id =
                db.insert(
                        "insert into notice(author_id,category_id,category_name,title,body)"
                            + " values(?,?,?,?,?)",
                        author,
                        in.id("categoryId"),
                        db.category(in, "NOTICE"),
                        in.text("title", 100),
                        in.text("body", 5000));
        event("NOTICE", id, "CREATE", null, "DRAFT", null);
        return detail(id);
    }

    @PatchMapping("/{id}")
    @Transactional
    Api edit(@PathVariable long id, @RequestBody Input in) {
        staff();
        var r = db.lock("notice", id);
        in.version(r);
        r.status("DRAFT", "WITHDRAWN");
        db.exec(
                "update notice set category_id=?,category_name=?,title=?,body=?,version=version+1"
                    + " where id=?",
                in.id("categoryId"),
                db.category(in, "NOTICE"),
                in.text("title", 100),
                in.text("body", 5000),
                id);
        event("NOTICE", id, "EDIT", r.str("status"), r.str("status"), null);
        return detail(id);
    }

    @PostMapping("/{id}/{action}")
    @Transactional
    Api action(@PathVariable long id, @PathVariable String action, @RequestBody Input in) {
        staff();
        var r = db.lock("notice", id);
        in.version(r);
        String next =
                switch (action) {
                    case "publish" -> {
                        r.status("DRAFT", "WITHDRAWN");
                        yield "PUBLISHED";
                    }
                    case "withdraw" -> {
                        r.status("PUBLISHED");
                        yield "WITHDRAWN";
                    }
                    case "delete" -> {
                        r.status("DRAFT", "WITHDRAWN");
                        yield "DELETED";
                    }
                    default -> throw Problem.missing();
                };
        if (next.equals("PUBLISHED"))
            db.exec("update notice set published_at=? where id=?", now(), id);
        db.exec("update notice set status=?,version=version+1 where id=?", next, id);
        event("NOTICE", id, action.toUpperCase(Locale.ROOT), r.str("status"), next, null);
        return Api.ok(
                Map.of("id", Long.toString(id), "status", next, "version", r.num("version") + 1));
    }
}
