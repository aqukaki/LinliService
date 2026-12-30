package cn.linli;

import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;

import java.math.*;
import java.time.*;
import java.util.*;

@RestController
@RequestMapping("/api/v1/admin/statistics")
class StatisticsController extends Business {
    StatisticsController(Db db, Clock clock) {
        super(db, clock);
    }

    @GetMapping
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    Api overview(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        User.require("ADMIN");
        var time = now();
        var begin = from == null ? time.toLocalDate().withDayOfMonth(1) : from;
        var end = to == null ? time.toLocalDate() : to;
        if (end.isBefore(begin)) throw Problem.invalid("to");
        var start = begin.atStartOfDay();
        var limit = end.plusDays(1).atStartOfDay();
        Row totals = new Row();
        totals.put("asOf", time.atOffset(ZoneOffset.ofHours(8)).toString());
        totals.put("from", begin);
        totals.put("to", end);
        totals.put(
                "notices",
                Map.of(
                        "total",
                        db.count(
                                "select count(*) from notice where published_at>=? and"
                                        + " published_at<?",
                                start,
                                limit)));
        for (String kind : List.of("REPAIR", "FEEDBACK")) {
            Row counts =
                    group(
                            "select status from ticket where created_at>=? and created_at<? and"
                                    + " kind=?",
                            start,
                            limit,
                            kind);
            counts.put(
                    "completionRate",
                    counts.num("total") == 0
                            ? null
                            : BigDecimal.valueOf(counts.num("COMPLETED") * 100)
                                    .divide(
                                            BigDecimal.valueOf(counts.num("total")),
                                            1,
                                            RoundingMode.HALF_UP));
            totals.put(kind.equals("REPAIR") ? "repairs" : "feedback", counts);
        }
        totals.put(
                "visits",
                group(
                        "select "
                                + VisitController.DISPLAY
                                + " as status from visit where created_at>=? and created_at<?",
                        time,
                        time,
                        start,
                        limit));
        Row events =
                group(
                        "select status from activity where published_at>=? and published_at<?",
                        start,
                        limit);
        events.put(
                "registered",
                db.count(
                        """
                        select count(*) from enrollment e join activity a on a.id=e.activity_id
                        where a.published_at>=? and a.published_at<? and e.status='REGISTERED'
                        """,
                        start,
                        limit));
        totals.put("activities", events);
        totals.put(
                "items",
                group(
                        "select status from idle_item where created_at>=? and created_at<?",
                        start,
                        limit));
        totals.put(
                "efficiency",
                db.one(
                        """
select round(avg(timestampdiff(minute,t.created_at,t.accepted_at)),1) as accept_minutes,
  round(avg(case when t.status='COMPLETED' then timestampdiff(minute,t.created_at,t.finished_at) end),1) as finish_minutes,
  count(r.score) as reviews,round(avg(r.score),2) as rating
from ticket t left join repair_review r on r.ticket_id=t.id where t.kind='REPAIR' and t.created_at>=? and t.created_at<?
""",
                        start,
                        limit));
        totals.put(
                "trend",
                db.list(
                        """
select cast(created_at as date) as report_date,count(*) as amount from ticket
where created_at>=? and created_at<? and kind='REPAIR'
group by cast(created_at as date) order by report_date desc limit 30
""",
                        start,
                        limit));
        totals.put(
                "community",
                db.one(
                        """
                        select count(case when kind='HELP' then 1 end) as help_count,
                        count(case when kind='HELP' and status='COMPLETED' then 1 end) as help_done,
                        count(case when kind<>'HELP' then 1 end) as lost_count,
                        count(case when kind<>'HELP' and status='COMPLETED' then 1 end) as lost_done
                        from community_post where created_at>=? and created_at<?
                        """,
                        start,
                        limit));
        totals.put(
                "facilities",
                db.list(
                        """
select f.name,sum(s.capacity) as capacity,sum((select count(*) from facility_booking b where b.slot_id=s.id and b.status='BOOKED')) as booked
from facility f join facility_slot s on f.id=s.facility_id where s.start_at>=? and s.start_at<? group by f.id,f.name order by f.id
""",
                        start,
                        limit));
        totals.put(
                "checked",
                db.count(
                        "select count(*) from activity_checkin c join enrollment e on"
                            + " e.id=c.enrollment_id join activity a on a.id=e.activity_id where"
                            + " a.published_at>=? and a.published_at<?",
                        start,
                        limit));
        return Api.ok(totals);
    }

    private Row group(String source, Object... args) {
        Row counts = new Row();
        long total = 0;
        for (String status :
                List.of(
                        "PENDING",
                        "COMPLETED",
                        "PROCESSING",
                        "RETURNED",
                        "CANCELLED",
                        "APPROVED",
                        "REJECTED",
                        "EXPIRED",
                        "ENDED",
                        "LISTED")) counts.put(status, 0);
        for (var r :
                db.list(
                        "select status,count(*) as amount from ("
                                + source
                                + ") stats group by status",
                        args)) {
            counts.put(r.str("status"), r.num("amount"));
            total += r.num("amount");
        }
        counts.put("total", total);
        return counts;
    }
}
