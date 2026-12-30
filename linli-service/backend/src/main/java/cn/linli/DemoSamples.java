package cn.linli;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

// Fictional samples for the local demonstrator only.
final class DemoSamples {
    private DemoSamples() {}

    static void populate(Db db) {
        long staff = account(db, "staff"),
                resident = account(db, "resident"),
                neighbor = account(db, "neighbor");
        var now = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
        long notice = category(db, "NOTICE", "LIFE");
        String[][] news = {
            {"公共阅览室开放时间调整", "阅览室现于每天 9:00 至 20:00 开放。请爱护公共书籍，离开时将书籍归位。"},
            {"周末社区便民服务安排", "本周六 9:30 至 11:30，社区广场提供小家电检修、缝补和磨刀服务。"},
            {"关于楼道公共区域清理的提醒", "请将鞋柜、自行车等个人物品收回室内，保持公共通道整洁通畅。"}
        };
        for (int i = 0; i < news.length; i++) {
            long id =
                    db.insert(
                            """
insert into notice(author_id,category_id,category_name,title,body,status,published_at,created_at)
values(?,?,'生活通知',?,?,'PUBLISHED',?,?)
""",
                            staff,
                            notice,
                            news[i][0],
                            news[i][1],
                            now.minusHours(3 - i),
                            now.minusHours(3 - i));
            sampleEvent(
                    db,
                    "NOTICE",
                    id,
                    staff,
                    "STAFF",
                    "PUBLISH",
                    "PUBLISHED",
                    now.minusHours(3 - i));
        }
        long task =
                db.insert(
                        """
insert into ticket(kind,resident_id,category_id,category_name,title,description,location,phone,request_id,request_digest)
values('REPAIR',?,?,'照明维修','单元入口感应灯不亮','晚上经过时灯不会自动亮起，请帮忙检查。','1 栋一楼入口','13800000001',?,'demo')
""",
                        resident,
                        category(db, "REPAIR", "LIGHT"),
                        UUID.randomUUID().toString());
        sampleEvent(db, "TICKET", task, resident, "RESIDENT", "SUBMIT", "PENDING", now);
        var start = now.toLocalDate().plusDays(5).atTime(10, 0);
        long activity =
                db.insert(
                        """
insert into activity(author_id,title,description,location,capacity,deadline,start_at,end_at,status,published_at)
values(?,'邻里植物交换日','带上一盆小绿植，和邻居交换养护心得。','社区中心花园',24,?,?,?,'PUBLISHED',?)
""",
                        staff,
                        start.minusHours(1),
                        start,
                        start.plusHours(2),
                        now);
        sampleEvent(db, "ACTIVITY", activity, staff, "STAFF", "PUBLISH", "PUBLISHED", now);
        long item =
                db.insert(
                        """
insert into idle_item(owner_id,category_id,category_name,name,condition_text,description,status,reviewer_id,reviewed_at,listed_at,request_id,request_digest)
values(?,?,'书籍','自然百科图册','九成新','全套四册，适合亲子共读。','LISTED',?,?,?,?, 'demo')
""",
                        neighbor,
                        category(db, "ITEM", "BOOK"),
                        staff,
                        now,
                        now,
                        UUID.randomUUID().toString());
        sampleEvent(db, "ITEM", item, neighbor, "RESIDENT", "SUBMIT", "PENDING", now);
        sampleEvent(db, "ITEM", item, staff, "STAFF", "REVIEW", "LISTED", now);
    }

    static void community(Db db) {
        // Upgrading an existing demo never replaces business records.
        if (db.count("select count(*) from community_post") != 0
                || db.count("select count(*) from facility") != 0
                || db.count(
                                "select count(*) from sys_user where username in"
                                    + " ('neighbor','staff','admin')")
                        != 3) return;
        var now = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
        long neighbor = account(db, "neighbor"), staff = account(db, "staff");
        String[][] samples = {
            {"FOUND", "捡到一串钥匙", "随身物品", "北门花坛旁", "请在申请中说明钥匙数量和挂件特征，核对后在社区服务站交接。"},
            {"HELP", "想借一把十字螺丝刀", "工具借用", "社区服务站", "给书架拧紧两颗螺丝，当天归还。"}
        };
        for (String[] s : samples) {
            long id =
                    db.insert(
                            """
insert into community_post(resident_id,kind,title,category,location,description,happened_at,status,version,request_id,request_digest)
values(?,?,?,?,?,?,?,'OPEN',1,?,'demo')
""",
                            neighbor,
                            s[0],
                            s[1],
                            s[2],
                            s[3],
                            s[4],
                            s[0].equals("HELP") ? null : now.minusHours(1),
                            UUID.randomUUID().toString());
            sampleEvent(db, "POST", id, neighbor, "RESIDENT", "SUBMIT", "PENDING", now);
            sampleEvent(db, "POST", id, staff, "STAFF", "APPROVE", "OPEN", now);
        }
        long f = db.insert("insert into facility(name,location) values('乒乓球室','社区活动中心二楼')");
        sampleEvent(db, "FACILITY", f, account(db, "admin"), "ADMIN", "CREATE", "ACTIVE", now);
        for (int day : new int[] {1, 2, 7, 14}) {
            var start = now.toLocalDate().plusDays(day).atTime(15, 0);
            long slot =
                    db.insert(
                            "insert into facility_slot(facility_id,start_at,end_at,capacity)"
                                + " values(?,?,?,4)",
                            f,
                            start,
                            start.plusHours(1));
            sampleEvent(db, "SLOT", slot, staff, "STAFF", "CREATE", "ACTIVE", now);
        }
    }

    private static void sampleEvent(
            Db db,
            String type,
            long id,
            long actor,
            String role,
            String action,
            String status,
            LocalDateTime time) {
        db.exec(
                "insert into"
                    + " operation_event(target_type,target_id,actor_id,actor_role,action,to_status,trace_id,created_at)"
                    + " values(?,?,?,?,?,?,?,?)",
                type,
                id,
                actor,
                role,
                action,
                status,
                "local-demo",
                time);
    }

    private static long account(Db db, String username) {
        return db.count("select id from sys_user where username=?", username);
    }

    private static long category(Db db, String group, String code) {
        return db.count("select id from dict_entry where group_code=? and code=?", group, code);
    }
}
