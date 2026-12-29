package cn.linli;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.http.ResponseEntity;

import java.security.*;
import java.time.*;
import java.util.*;

abstract class Business {
    final Db db;
    final Clock clock;

    Business(Db db, Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
    }

    User viewer() {
        return User.require("RESIDENT", "STAFF");
    }

    User resident() {
        return User.require("RESIDENT");
    }

    User staff() {
        return User.require("STAFF");
    }

    void event(String type, long id, String action, String from, String to, String note) {
        User a = User.me();
        db.event(a.id(), a.role(), type, id, action, from, to, note);
    }

    record Submission(long uid, String key, String digest, Long existing) {
        ResponseEntity<Api> result(long id) {
            return ResponseEntity.status(existing == null ? 201 : 200)
                    .body(Api.ok(Map.of("id", Long.toString(id))));
        }
    }

    // Serialize retries by resident, even when the target row does not exist yet.
    Submission submission(String table, Input input, String key) {
        long uid = resident().id();
        if (key.isBlank() || key.length() > 64) throw Problem.invalid("Idempotency-Key");
        String digest;
        try {
            var json = new ObjectMapper().writeValueAsBytes(new TreeMap<>(input));
            digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
        db.lock("sys_user", uid).status("ACTIVE");
        String owner = table.equals("idle_item") ? "owner_id" : "resident_id";
        Row prior =
                db.find(
                        "select id,request_digest from "
                                + table
                                + " where "
                                + owner
                                + "=? and request_id=?",
                        uid,
                        key);
        if (prior != null && !digest.equals(prior.str("requestDigest")))
            throw new Problem(409, "KEY_REUSED", "请重新提交已修改的内容");
        return new Submission(uid, key, digest, prior == null ? null : prior.id());
    }

    void clean(Row r) {
        r.remove("requestId");
        r.remove("requestDigest");
    }

    void requireBefore(LocalDateTime time) {
        if (!now().isBefore(time)) throw new Problem(409, "DEADLINE_PASSED", "已过操作时间");
    }
}
