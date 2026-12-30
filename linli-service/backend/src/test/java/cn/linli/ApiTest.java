package cn.linli;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.*;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.*;
import java.util.concurrent.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
abstract class ApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired Db db;
    static final String PASSWORD = "Linli@2026";

    static Map<String, Object> data(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put(kv[i].toString(), kv[i + 1]);
        return m;
    }

    class Client {
        MockHttpSession session = new MockHttpSession();
        String token, key, address="127.0.0.1";
        jakarta.servlet.http.Cookie device;
        JsonNode me;

        Client() throws Exception {
            csrf();
        }

        void csrf() throws Exception {
            token = get("/auth/csrf").path("token").asText();
        }

        JsonNode call(String method, String path, Object body, int expected) throws Exception {
            if (session.isInvalid()) session = new MockHttpSession();
            var b = request(HttpMethod.valueOf(method), "/api/v1" + path).session(session);
            if (device != null) b.cookie(device);
            b.with(r -> {r.setRemoteAddr(address);return r;});
            if (token != null) b.header("X-CSRF-TOKEN", token);
            if (key != null) b.header("Idempotency-Key", key);
            if (body != null)
                b.contentType("application/json").content(mapper.writeValueAsBytes(body));
            var result = mvc.perform(b).andReturn();
            var resp = result.getResponse();
            if (resp.getCookie("LINLI_RECOVERY") != null) device = resp.getCookie("LINLI_RECOVERY");
            String raw = resp.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            assertEquals(expected, resp.getStatus(), path + " " + raw);
            if (result.getRequest().getSession(false) != null)
                session = (MockHttpSession) result.getRequest().getSession(false);
            var json = mapper.readTree(raw);
            return expected >= 400 ? json : json.path("data");
        }

        JsonNode get(String path) throws Exception {
            return call("GET", path, null, 200);
        }

        JsonNode post(String path, Object body) throws Exception {
            return call("POST", path, body, 200);
        }

        JsonNode create(String path, Object body) throws Exception {
            key = UUID.randomUUID().toString();
            return call("POST", path, body, 201);
        }

        JsonNode action(String path, int version, Object... kv) throws Exception {
            var body = data(kv);
            body.put("version", version);
            return post(path, body);
        }
    }

    Client login(String name) throws Exception {
        Client c = new Client();
        c.me = c.post("/auth/login", data("username", name, "password", PASSWORD));
        c.csrf();
        return c;
    }

    long category(String group) {
        return db.count("select min(id) from dict_entry where group_code=?", group);
    }

    // Use two independent authenticated sessions and wait until both requests are ready.
    void assertSingleWinner(String path, Client first, Object body, Client second, Object other)
            throws Exception {
        var start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> racePost(start, path, first, body));
            var b = pool.submit(() -> racePost(start, path, second, other));
            int x = a.get(10, TimeUnit.SECONDS);
            int y = b.get(10, TimeUnit.SECONDS);
            assertEquals(List.of(200, 409), List.of(Math.min(x, y), Math.max(x, y)));
        }
    }

    private int racePost(CyclicBarrier start, String path, Client c, Object body) throws Exception {
        var req = request(HttpMethod.POST, "/api/v1" + path)
                .session(c.session)
                .header("X-CSRF-TOKEN", c.token)
                .contentType("application/json")
                .content(mapper.writeValueAsBytes(body));
        start.await(5, TimeUnit.SECONDS);
        return mvc.perform(req).andReturn().getResponse().getStatus();
    }
}
