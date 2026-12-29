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
