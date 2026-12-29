package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class CatalogTest extends ApiTest {
    @Test
    void archivedCategoryKeepsExistingTicketReadable() throws Exception {
        var admin = login("admin");
        var r = login("resident");
        var staff = login("staff");
        long categoryId = category("REPAIR");
        String original = db.one("select name from dict_entry where id=?", categoryId).str("name");
        var body = data("kind", "REPAIR", "categoryId", categoryId, "title", "楼道灯",
                "description", "灯不亮", "location", "门厅", "phone", "13800000000");
        String path = "/tickets/" + r.create("/tickets", body).get("id").asText();
        admin.call("PATCH", "/admin/dictionary/" + categoryId,
                data("version", 0, "name", "停用分类", "enabled", false), 200);
        r.key = java.util.UUID.randomUUID().toString();
        r.call("POST", "/tickets", body, 400);
        staff.action(path + "/accept", 0);
        staff.action(path + "/complete", 1, "note", "已修复");
        var detail = r.get(path);
        assertEquals("COMPLETED", detail.get("status").asText());
        assertEquals(original, detail.get("categoryName").asText());
    }

    @Test
    void references() throws Exception {
        var a = login("admin");
        var stop = data("version", 0, "enabled", false);
        a.call("PATCH", "/admin/houses/1", stop, 409);
        a.call("PATCH", "/admin/buildings/1", stop, 409);
        var b = a.create("/admin/buildings", data("code", "C", "name", "3 栋"));
        var h = a.create("/admin/houses", data("buildingId", b.get("id"), "roomNo", "301"));
        a.call("PATCH", "/admin/houses/" + h.get("id").asText(), stop, 200);
        a.call("PATCH", "/admin/buildings/" + b.get("id").asText(), stop, 200);
        assertFalse(a.get("/public/houses").toString().contains("301"));
    }

    @Test
    void dictionary() throws Exception {
        var a = login("admin");
        var r =
                a.create(
                        "/admin/dictionary",
                        data("groupCode", "ITEM", "code", "LAMP", "name", "灯具"));
        assertTrue(a.get("/options?groupCode=ITEM").toString().contains("灯具"));
        a.call(
                "PATCH",
                "/admin/dictionary/" + r.get("id").asText(),
                data("version", 0, "enabled", false),
                200);
        assertFalse(a.get("/options?groupCode=ITEM").toString().contains("灯具"));
        login("staff").call("GET", "/admin/dictionary", null, 403);
    }
}
