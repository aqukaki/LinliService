package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class DemoTest extends ApiTest {
    @Test
    void sampleData() throws Exception {
        DemoSamples.populate(db);
        DemoSamples.community(db);
        DemoSamples.community(db);
        var r = login("resident");
        assertEquals(1, r.get("/posts?board=help").get("total").asInt());
        assertEquals(1, r.get("/posts?board=lost").get("total").asInt());
        assertEquals(4, r.get("/facilities/slots").get("total").asInt());
        assertEquals(3, r.get("/notices").get("total").asInt());
        assertEquals(1, r.get("/tickets").get("total").asInt());
        assertEquals(1, r.get("/activities").get("total").asInt());
        assertEquals(1, r.get("/items").get("total").asInt());
    }
}
