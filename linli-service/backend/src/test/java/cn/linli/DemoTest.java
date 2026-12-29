package cn.linli;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class DemoTest extends ApiTest {
    @Test
    void sampleData() throws Exception {
        DemoSamples.populate(db);
        var r = login("resident");
        assertEquals(3, r.get("/notices").get("total").asInt());
        assertEquals(1, r.get("/tickets").get("total").asInt());
        assertEquals(1, r.get("/activities").get("total").asInt());
        assertEquals(1, r.get("/items").get("total").asInt());
    }
}
