package cn.linli;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.util.*;

@RestController
@RequestMapping("/api/v1/chat/groups")
class ChatGroupController extends Business {
    private static final String ACTIVE = "u.status='ACTIVE' and r.code in ('RESIDENT','STAFF')";
    private static final int MAX_MEMBERS = 200;

    ChatGroupController(Db db, Clock clock) {
        super(db, clock);
    }

    @GetMapping
    Api list() {
        long me = viewer().id();
        return Api.ok(
                db.list(
                        """
select g.id,g.name,g.owner_id,
  (select count(*) from chat_group_member x where x.group_id=g.id) as member_count,
  m.created_at,left(m.body,60) as preview,
  (select su.name from sys_user su where su.id=m.sender_id) as sender_name,
  (select count(*) from chat_group_message d where d.group_id=g.id and d.id>gm.last_read_id
    and d.sender_id<>?) as unread
from chat_group g
join chat_group_member gm on gm.group_id=g.id and gm.user_id=?
left join chat_group_message m on m.id=(select max(id) from chat_group_message where group_id=g.id)
order by coalesce(m.id,0) desc,g.id desc
""",
                        me,
                        me));
    }

    @PostMapping
    @Transactional
    Api create(@RequestBody Input in) {
        long me = staff().id();
        String name = in.text("name", 40);
        List<Long> ids = parseMembers(in.optional("members", 4000));
        long id =
                db.insert(
                        "insert into chat_group(name,owner_id,created_at) values(?,?,?)",
                        name,
                        me,
                        now());
        db.exec(
                "insert into chat_group_member(group_id,user_id,last_read_id,joined_at)"
                        + " values(?,?,0,?)",
                id,
                me,
                now());
        addMembers(id, ids, me);
        return Api.ok(Long.toString(id));
    }

    @DeleteMapping("/{id}")
    @Transactional
    Api dissolve(@PathVariable long id) {
        long me = staff().id();
        Row group = db.lock("chat_group", id);
        if (group.num("ownerId") != me) throw Problem.denied();
        db.exec("delete from chat_group_message where group_id=?", id);
        db.exec("delete from chat_group_member where group_id=?", id);
        db.exec("delete from chat_group where id=?", id);
        return Api.ok(true);
    }

    @PostMapping("/{id}/members")
    @Transactional
    Api invite(@PathVariable long id, @RequestBody Input in) {
        long me = staff().id();
        Row group = db.lock("chat_group", id);
        if (group.num("ownerId") != me) throw Problem.denied();
        List<Long> ids = parseMembers(in.optional("members", 4000));
        if (ids.isEmpty()) throw Problem.invalid("members");
        addMembers(id, ids, me);
        return Api.ok(true);
    }

    @DeleteMapping("/{id}/members/me")
    @Transactional
    Api leave(@PathVariable long id) {
        long me = viewer().id();
        Row group = db.lock("chat_group", id);
        if (group.num("ownerId") == me)
            throw new Problem(409, "OWNER_CANNOT_LEAVE", "群主不能退出社群，请解散社群");
        if (db.exec("delete from chat_group_member where group_id=? and user_id=?", id, me) != 1)
            throw Problem.missing();
        return Api.ok(true);
    }

    private List<Long> parseMembers(String raw) {
        if (raw == null) return List.of();
        var ids = new LinkedHashSet<Long>();
        for (String part : raw.split(",")) {
            String value = part.strip();
            if (value.isEmpty()) continue;
            long id;
            try {
                id = Long.parseLong(value);
            } catch (NumberFormatException e) {
                throw Problem.invalid("members");
            }
            if (id < 1) throw Problem.invalid("members");
            ids.add(id);
        }
        if (ids.size() > MAX_MEMBERS) throw Problem.invalid("members");
        return List.copyOf(ids);
    }

    private void addMembers(long groupId, List<Long> ids, long owner) {
        List<Long> targets = new ArrayList<>();
        for (long uid : ids) {
            if (uid == owner) continue;
            if (db.find(
                            "select u.id from sys_user u join sys_role r on r.id=u.role_id"
                                    + " where u.id=? and "
                                    + ACTIVE,
                            uid)
                    == null) throw Problem.invalid("members");
            targets.add(uid);
        }
        if (targets.isEmpty()) return;
        var existing = new HashSet<Long>();
        for (Row r : db.list("select user_id from chat_group_member where group_id=?", groupId)) {
            existing.add(r.num("userId"));
        }
        long latest =
                db.count("select coalesce(max(id),0) from chat_group_message where group_id=?", groupId);
        for (long uid : targets) {
            if (existing.contains(uid)) continue;
            if (existing.size() >= MAX_MEMBERS) throw Problem.invalid("members");
            db.exec(
                    "insert into chat_group_member(group_id,user_id,last_read_id,joined_at)"
                            + " values(?,?,?,?)",
                    groupId,
                    uid,
                    latest,
                    now());
            existing.add(uid);
        }
    }

    @GetMapping("/{id}/members")
    Api members(@PathVariable long id) {
        long me = viewer().id();
        membership(me, id);
        Row group =
                db.one(
                        "select g.id,g.name,g.owner_id,u.name as owner_name from chat_group g"
                                + " join sys_user u on u.id=g.owner_id where g.id=?",
                        id);
        long owner = group.num("ownerId");
        group.put(
                "members",
                db.list(
                        """
select u.id,u.name,r.code as role,
  (select a.id from profile_avatar a where a.user_id=u.id) as avatar_id
from chat_group_member gm
join sys_user u on u.id=gm.user_id join sys_role r on r.id=u.role_id
where gm.group_id=?
order by (gm.user_id=?) desc,gm.joined_at,u.id
""",
                        id,
                        owner));
        return Api.ok(group);
    }

    private void membership(long me, long groupId) {
        if (db.count(
                        "select count(*) from chat_group_member where group_id=? and user_id=?",
                        groupId,
                        me)
                == 0) throw Problem.missing();
    }

    @GetMapping("/{id}")
    Api history(
            @PathVariable long id,
            @RequestParam(defaultValue = "9223372036854775807") long before) {
        long me = viewer().id();
        membership(me, id);
        var rows =
                db.list(
                        """
select m.id,m.sender_id,u.name as sender_name,r.code as sender_role,
  (select a.id from profile_avatar a where a.user_id=m.sender_id) as sender_avatar_id,
  m.body,m.created_at
from chat_group_message m join sys_user u on u.id=m.sender_id join sys_role r on r.id=u.role_id
where m.group_id=? and m.id<? order by m.id desc limit 41
""",
                        id,
                        before);
        boolean more = rows.size() > 40;
        if (more) rows.removeLast();
        Collections.reverse(rows);
        return Api.ok(Map.of("records", rows, "more", more));
    }

    @PostMapping("/{id}")
    @Transactional
    Api post(@PathVariable long id, @RequestBody Input in) {
        long me = viewer().id();
        String body = in.text("body", 1000), key = in.text("requestId", 64);
        db.lock("chat_group", id);
        membership(me, id);
        Row prior =
                db.find(
                        "select id,group_id,body from chat_group_message"
                                + " where sender_id=? and request_id=?",
                        me,
                        key);
        if (prior != null) {
            if (prior.num("groupId") != id || !prior.str("body").equals(body))
                throw Problem.conflict();
            return Api.ok(prior.str("id"));
        }
        return Api.ok(
                Long.toString(
                        db.insert(
                                "insert into"
                                        + " chat_group_message(group_id,sender_id,body,request_id,created_at)"
                                        + " values(?,?,?,?,?)",
                                id,
                                me,
                                body,
                                key,
                                now())));
    }

    @PostMapping("/{id}/read")
    @Transactional
    Api read(@PathVariable long id, @RequestBody Input in) {
        long me = viewer().id();
        membership(me, id);
        long last = in.id("last");
        db.one("select id from chat_group_message where id=? and group_id=?", last, id);
        db.exec(
                "update chat_group_member set last_read_id=case when last_read_id<? then ?"
                        + " else last_read_id end where group_id=? and user_id=?",
                last,
                last,
                id,
                me);
        return Api.ok(true);
    }
}
