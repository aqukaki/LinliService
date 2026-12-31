package cn.linli;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;

@RestController
@RequestMapping("/api/v1/chat")
class ChatController extends Business {
    ChatController(Db db, Clock clock) {
        super(db, clock);
    }

    private static final String ACTIVE = "u.status='ACTIVE' and r.code in ('RESIDENT','STAFF')";

    // Only one short-lived signal per sender. No draft text is stored.
    private record Typing(long peer, long until) {}
    private final Map<Long, Typing> typing = new ConcurrentHashMap<>();

    @Scheduled(fixedDelay = 60000)
    void expireTyping() {
        long now = clock.millis();
        typing.entrySet().removeIf(entry -> entry.getValue().until() <= now);
    }

    @PostMapping("/{peer}/typing")
    Api typing(@PathVariable long peer, @RequestBody Input in) {
        long me = viewer().id();
        checkPeer(me, peer);
        if (in.choice("state", "start", "stop").equals("start")) {
            typing.put(me, new Typing(peer, clock.millis() + 6000));
        } else {
            stopTyping(me, peer);
        }
        return Api.ok(true);
    }

    private void stopTyping(long me, long peer) {
        typing.computeIfPresent(me, (key, signal) -> signal.peer() == peer ? null : signal);
    }

    private void checkPeer(long me, long peer) {
        if (me == peer) throw Problem.denied();
        db.one(
                "select u.id from sys_user u join sys_role r on r.id=u.role_id where u.id=? and "
                        + ACTIVE,
                peer);
    }

    @GetMapping("/unread")
    Api unread() {
        long me = viewer().id();
        long direct =
                db.count(
                        "select count(*) from direct_message m join sys_user u on u.id=m.sender_id"
                                + " join sys_role r on r.id=u.role_id where m.recipient_id=? and"
                                + " m.read_at is null and not exists (select 1 from chat_clear c"
                                + " where c.owner_id=m.recipient_id and c.peer_id=m.sender_id and c.last_id>=m.id) and "
                                + ACTIVE,
                        me);
        long groups =
                db.count(
                        "select count(*) from chat_group_message m join chat_group_member gm"
                                + " on gm.group_id=m.group_id and gm.user_id=?"
                                + " where m.sender_id<>? and m.id>gm.last_read_id",
                        me,
                        me);
        return Api.ok(direct + groups);
    }

    // Only expose staff, prior contacts and fuzzy resident name matches.
    @GetMapping("/people")
    Api people(@RequestParam(defaultValue = "") String name) {
        long me = viewer().id();
        String term = name.strip();
        String filter = term.isEmpty() ? "" : " or lower(u.name) like ? escape '!'";
        List<Object> args = new ArrayList<>(List.of(me, me, me, me));
        if (!term.isEmpty()) {
            args.add(
                    "%"
                            + term.toLowerCase(Locale.ROOT)
                                    .replace("!", "!!")
                                    .replace("%", "!%")
                                    .replace("_", "!_")
                            + "%");
        }
        return Api.ok(
                db.list(
                        """
select u.id,u.name,r.code as role,m.created_at,left(m.body,60) as preview,
(select id from profile_avatar where user_id=u.id) as avatar_id,
  (select count(*) from direct_message d where d.sender_id=u.id and d.recipient_id=? and d.read_at is null
    and not exists (select 1 from chat_clear c where c.owner_id=d.recipient_id and c.peer_id=d.sender_id and c.last_id>=d.id)) as unread
from sys_user u join sys_role r on r.id=u.role_id
left join (
  select peer,max(message_id) as latest from (
    select recipient_id as peer,id as message_id from direct_message d where sender_id=?
      and not exists (select 1 from chat_clear c where c.owner_id=d.sender_id and c.peer_id=d.recipient_id and c.last_id>=d.id)
    union all
    select sender_id as peer,id as message_id from direct_message d where recipient_id=?
      and not exists (select 1 from chat_clear c where c.owner_id=d.recipient_id and c.peer_id=d.sender_id and c.last_id>=d.id)
  ) both_sides group by peer
) recent on recent.peer=u.id
left join direct_message m on m.id=recent.latest
where u.id<>? and (m.id is not null or r.code='STAFF'"""
                                + filter
                                + ") and "
                                + ACTIVE
                                + " order by m.id desc,u.id limit 80",
                        args.toArray()));
    }

    @GetMapping("/{peer}")
    Api history(
            @PathVariable long peer,
            @RequestParam(defaultValue = "9223372036854775807") long before) {
        long me = viewer().id();
        checkPeer(me, peer);
        long cleared = clearedThrough(me, peer);
        var rows =
                db.list(
                        """
                        select id,sender_id,body,created_at,read_at from direct_message
                        where ((sender_id=? and recipient_id=?) or (sender_id=? and recipient_id=?))
                        and id>? and id<? order by id desc limit 41
                        """,
                        me,
                        peer,
                        peer,
                        me,
                        cleared,
                        before);
        boolean more = rows.size() > 40;
        if (more) rows.removeLast();
        Collections.reverse(rows);
        Typing signal = typing.get(peer);
        boolean writing = signal != null && signal.peer() == me && signal.until() > clock.millis();
        return Api.ok(Map.of("records", rows, "more", more, "typing", writing, "clearedThrough", Long.toString(cleared)));
    }

    private void lockPair(long me, long peer) {
        db.lock("sys_user", Math.min(me, peer)).status("ACTIVE");
        db.lock("sys_user", Math.max(me, peer)).status("ACTIVE");
        checkPeer(me, peer);
    }

    private long clearedThrough(long owner, long peer) {
        return db.count("select coalesce(max(last_id),0) from chat_clear where owner_id=? and peer_id=?",
                owner, peer);
    }

    @PostMapping("/{peer}/clear")
    @Transactional
    Api clear(@PathVariable long peer, @RequestBody Input in) {
        long me = viewer().id(), last = in.id("last");
        lockPair(me, peer);
        // Only clear through the message shown when the user opened the confirmation.
        if (last <= clearedThrough(me, peer)) return Api.ok(true);
        String pair = "((sender_id=? and recipient_id=?) or (sender_id=? and recipient_id=?))";
        db.one("select id from direct_message where id=? and " + pair, last, me, peer, peer, me);
        if (db.exec("update chat_clear set last_id=? where owner_id=? and peer_id=?", last, me, peer) == 0) {
            db.exec("insert into chat_clear(owner_id,peer_id,last_id) values(?,?,?)", me, peer, last);
        }
        long shared = Math.min(last, clearedThrough(peer, me));
        if (shared > 0) {
            db.exec("delete from direct_message where id<=? and " + pair, shared, me, peer, peer, me);
        }
        return Api.ok(true);
    }

    @PostMapping("/{peer}")
    @Transactional
    Api post(@PathVariable long peer, @RequestBody Input in) {
        long me = viewer().id();
        String body = in.text("body", 1000), key = in.text("requestId", 64);
        lockPair(me, peer);
        stopTyping(me, peer);
        Row prior =
                db.find(
                        "select id,recipient_id,body from direct_message where sender_id=? and"
                                + " request_id=?",
                        me,
                        key);
        if (prior != null) {
            if (prior.num("recipientId") != peer || !prior.str("body").equals(body))
                throw Problem.conflict();
            return Api.ok(prior.str("id"));
        }
        return Api.ok(
                Long.toString(
                        db.insert(
                                "insert into"
                                    + " direct_message(sender_id,recipient_id,body,request_id,created_at)"
                                    + " values(?,?,?,?,?)",
                                me,
                                peer,
                                body,
                                key,
                                now())));
    }

    @PostMapping("/{peer}/read")
    Api read(@PathVariable long peer, @RequestBody Input in) {
        long me = viewer().id();
        checkPeer(me, peer);
        return Api.ok(
                db.exec(
                        "update direct_message set read_at=? where sender_id=? and recipient_id=?"
                                + " and read_at is null and id>? and id between ? and ?",
                        now(),
                        peer,
                        me,
                        clearedThrough(me, peer),
                        in.id("first"),
                        in.id("last")));
    }
}
