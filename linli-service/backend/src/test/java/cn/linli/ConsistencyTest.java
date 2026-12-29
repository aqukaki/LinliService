package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;


class ConsistencyTest extends ApiTest {
    @Autowired PlatformTransactionManager manager;

    @Test
    void concurrentSelectionHasOneRecipient() throws Exception {
        var owner = login("resident");
        var otherWindow = login("resident");
        var staff = login("staff");
        var item = data("categoryId", category("ITEM"), "name", "旧书",
                "conditionText", "九成新", "description", "仅此一本");
        String id = owner.create("/items", item).get("id").asText();
        String path = "/items/" + id;
        try {
            staff.action(path + "/review", 0, "decision", "APPROVE");
            var a = login("friend").post(path + "/intents", data()).get("id").asText();
            var b = login("neighbor").post(path + "/intents", data()).get("id").asText();
            assertSingleWinner(path + "/select", owner, data("version", 1, "intentId", a),
                    otherWindow, data("version", 1, "intentId", b));
            assertEquals("RESERVED", owner.get(path).get("status").asText());
            for (String state : new String[]{"SELECTED", "NOT_SELECTED"}) {
                assertEquals(1, db.count(
                        "select count(*) from item_intent where item_id=? and status=?", id, state));
            }
        } finally {
            db.exec("delete from operation_event where target_type='INTENT' and target_id in"
                    + " (select id from item_intent where item_id=?)", id);
            db.exec("delete from operation_event where target_type='ITEM' and target_id=?", id);
            db.exec("delete from item_intent where item_id=?", id);
            db.exec("delete from idle_item where id=?", id);
        }
    }

    @Test
    void twoWorkersOnlyOneAcceptance() throws Exception {
        Client a = login("staff"), b = login("staff"), r = login("resident");
        var body =
                data(
                        "kind",
                        "REPAIR",
                        "categoryId",
                        category("REPAIR"),
                        "title",
                        "并发测试",
                        "description",
                        "灯坏了",
                        "location",
                        "大门",
                        "phone",
                        "13800000000");
        var id = r.create("/tickets", body).get("id").asText();
        try {
            var version = data("version", 0);
            assertSingleWinner("/tickets/" + id + "/accept", a, version, b, version);
            assertEquals(2, r.get("/tickets/" + id).get("history").size());
        } finally {
            db.exec("delete from operation_event where target_type='TICKET' and target_id=?", id);
            db.exec("delete from ticket where id=?", id);
        }
    }

    @Test
    void rollbackIncludesHistory() throws Exception {
        var r = login("resident");
        var body =
                data(
                        "kind",
                        "FEEDBACK",
                        "categoryId",
                        category("FEEDBACK"),
                        "title",
                        "回滚验证",
                        "description",
                        "请忽略");
        var tx = new TransactionTemplate(manager);
        String id =
                tx.execute(
                        status -> {
                            try {
                                var created = r.create("/tickets", body);
                                status.setRollbackOnly();
                                return created.get("id").asText();
                            } catch (Exception e) {
                                throw new IllegalStateException(e);
                            }
                        });
        assertEquals(0, db.count("select count(*) from ticket where id=?", id));
        assertEquals(
                0,
                db.count(
                        "select count(*) from operation_event where target_type='TICKET' and"
                            + " target_id=?",
                        id));
    }
}
