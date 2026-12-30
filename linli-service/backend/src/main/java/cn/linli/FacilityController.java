package cn.linli;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.util.*;

@RestController
@RequestMapping("/api/v1/facilities")
class FacilityController extends Business {
    FacilityController(Db db, Clock clock) {
        super(db, clock);
    }

    @GetMapping
    Api list() {
        User.require("ADMIN", "RESIDENT", "STAFF");
        return Api.ok(db.list("select * from facility order by id desc"));
    }

    @PostMapping
    @Transactional
    Api create(@RequestBody Input in) {
        User.require("ADMIN");
        long id =
                db.insert(
                        "insert into facility(name,location) values(?,?)",
                        in.text("name", 80),
                        in.text("location", 100));
        event("FACILITY", id, "CREATE", null, "ACTIVE", null);
        return Api.ok(db.lock("facility", id));
    }

    @PostMapping("/{id}/status")
    @Transactional
    Api status(@PathVariable long id, @RequestBody Input in) {
        User.require("ADMIN");
        db.lock("facility", id);
        boolean active = in.choice("status", "ACTIVE", "PAUSED").equals("ACTIVE");
        db.exec("update facility set enabled=? where id=?", active, id);
        event("FACILITY", id, active ? "ENABLE" : "DISABLE", null, in.get("status"), null);
        return Api.ok(id);
    }

    @PostMapping("/{id}/slots")
    @Transactional
    Api add(@PathVariable long id, @RequestBody Input in) {
        staff();
        if (!db.lock("facility", id).flag("enabled")) throw Problem.conflict();
        var start = in.time("startAt");
        var end = in.time("endAt");
        requireBefore(start);
        if (!end.isAfter(start)) throw Problem.invalid("endAt");
        if (db.count(
                        "select count(*) from facility_slot where facility_id=? and start_at<? and"
                            + " end_at>?",
                        id,
                        end,
                        start)
                > 0) throw new Problem(409, "OVERLAP", "该设施已有重叠时段");
        long slot =
                db.insert(
                        "insert into facility_slot(facility_id,start_at,end_at,capacity)"
                            + " values(?,?,?,?)",
                        id,
                        start,
                        end,
                        in.number("capacity", 1, 500));
        event("SLOT", slot, "CREATE", null, "ACTIVE", null);
        return Api.ok(db.lock("facility_slot", slot));
    }

    @GetMapping("/slots")
    Api slots(@RequestParam Map<String, String> q) {
        User u = viewer();
        var query =
                db.query(
                        """
select s.*,f.name,f.location,f.enabled as facility_enabled,b.status as booking_status,
(select count(*) from facility_booking t where t.slot_id=s.id and t.status='BOOKED') as booked
from facility_slot s join facility f on f.id=s.facility_id
left join facility_booking b on b.slot_id=s.id and b.resident_id=? where 1=1
""",
                        u.id());
        boolean mine = !u.staff() && "1".equals(q.get("mine"));
        if (mine) query.and("b.id is not null");
        else if (!u.staff()) query.and("s.start_at>?", now());
        else if (!"1".equals(q.get("past"))) query.and("s.end_at>?", now());
        var page =
                query.eq(q, "facilityId", "s.facility_id")
                        .dates(q, "s.start_at")
                        .page(q, mine ? "s.start_at desc" : "s.start_at,s.id");
        for (Row s : page.records()) {
            s.put("started", !now().isBefore(s.time("startAt")));
            s.put("ended", !now().isBefore(s.time("endAt")));
        }
        return Api.ok(page);
    }

    @GetMapping("/slots/{id}/roster")
    Api roster(@PathVariable long id) {
        staff();
        return Api.ok(
                db.list(
                        "select u.name,b.created_at from facility_booking b join sys_user u on"
                            + " u.id=b.resident_id where b.slot_id=? and b.status='BOOKED' order by"
                            + " b.id",
                        id));
    }

    @PostMapping("/slots/{id}/{action}")
    @Transactional
    Api change(@PathVariable long id, @PathVariable String action) {
        if (action.equals("pause") || action.equals("resume")) {
            staff();
            var s = db.lock("facility_slot", id);
            requireBefore(s.time("startAt"));
            db.exec("update facility_slot set enabled=? where id=?", action.equals("resume"), id);
            event(
                    "SLOT",
                    id,
                    action.toUpperCase(Locale.ROOT),
                    null,
                    action.equals("resume") ? "ACTIVE" : "PAUSED",
                    null);
            return Api.ok(id);
        }
        long uid = resident().id();
        db.lock("sys_user", uid).status("ACTIVE");
        long facility =
                db.one("select facility_id from facility_slot where id=?", id).num("facilityId");
        Row f = db.lock("facility", facility);
        Row s = db.lock("facility_slot", id);
        requireBefore(s.time("startAt"));
        Row previous =
                db.find(
                        "select id,status from facility_booking where slot_id=? and resident_id=?",
                        id,
                        uid);
        long booking;
        if (action.equals("book")) {
            if (!f.flag("enabled") || !s.flag("enabled")) throw Problem.conflict();
            if (db.count(
                            "select count(*) from facility_booking where slot_id=? and"
                                + " status='BOOKED'",
                            id)
                    >= s.num("capacity")) throw new Problem(409, "FULL", "该时段已约满");
            if (db.count(
                            """
select count(*) from facility_booking b join facility_slot s on s.id=b.slot_id
where b.resident_id=? and b.status='BOOKED' and s.start_at<? and s.end_at>?
""",
                            uid,
                            s.time("endAt"),
                            s.time("startAt"))
                    > 0) throw new Problem(409, "OVERLAP", "您在这个时段已有预约");
            if (previous == null)
                booking =
                        db.insert(
                                "insert into facility_booking(slot_id,resident_id,status)"
                                    + " values(?,?,'BOOKED')",
                                id,
                                uid);
            else {
                previous.status("CANCELLED");
                booking = previous.id();
                db.exec(
                        "update facility_booking set status='BOOKED',created_at=? where id=?",
                        now(),
                        booking);
            }
        } else if (action.equals("cancel")) {
            if (previous == null) throw Problem.missing();
            previous.status("BOOKED");
            booking = previous.id();
            db.exec("update facility_booking set status='CANCELLED' where id=?", booking);
        } else throw Problem.missing();
        event(
                "BOOKING",
                booking,
                action.toUpperCase(Locale.ROOT),
                previous == null ? null : previous.str("status"),
                action.equals("book") ? "BOOKED" : "CANCELLED",
                null);
        return Api.ok(booking);
    }
}
