package cn.linli;

import org.springframework.dao.*;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.*;

record Api(String code, String message, Object data, String traceId) {
    static String trace() {
        var req =
                ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes())
                        .getRequest();
        return String.valueOf(req.getAttribute("trace"));
    }

    static Api ok(Object data) {
        return new Api("OK", "操作成功", data, trace());
    }
}

class Problem extends RuntimeException {
    final int status;
    final String code;
    final String field;

    Problem(int status, String code, String message) {
        this(status, code, message, null);
    }

    Problem(int status, String code, String message, String field) {
        super(message);
        this.status = status;
        this.code = code;
        this.field = field;
    }

    static Problem missing() {
        return new Problem(404, "NOT_FOUND", "记录不存在或不可见");
    }

    static Problem denied() {
        return new Problem(403, "FORBIDDEN", "没有此操作权限");
    }

    static Problem invalid(String field) {
        return new Problem(400, "INVALID_FIELD", "请检查输入内容", field);
    }

    static Problem conflict() {
        return new Problem(409, "STATE_CONFLICT", "记录已变化或当前状态不允许操作，请刷新");
    }
}

@RestControllerAdvice
class Errors {
    @ExceptionHandler(Problem.class)
    ResponseEntity<Api> problem(Problem p) {
        Object detail =
                p.field == null ? null : Map.of("fieldErrors", Map.of(p.field, p.getMessage()));
        return ResponseEntity.status(p.status)
                .body(new Api(p.code, p.getMessage(), detail, Api.trace()));
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class,
        ServletRequestBindingException.class,
        DateTimeParseException.class,
        NumberFormatException.class
    })
    ResponseEntity<Api> invalid(Exception ex) {
        return problem(Problem.invalid("request"));
    }

    @ExceptionHandler(DuplicateKeyException.class)
    ResponseEntity<Api> duplicate() {
        return problem(new Problem(409, "DUPLICATE", "该记录已存在，请勿重复提交"));
    }

    @ExceptionHandler(ConcurrencyFailureException.class)
    ResponseEntity<Api> conflict() {
        return problem(Problem.conflict());
    }
}

class Input extends LinkedHashMap<String, String> {
    String optional(String key, int max) {
        String v = get(key);
        if (v == null || v.isBlank()) return null;
        if (v.strip().length() > max) throw Problem.invalid(key);
        return v.strip();
    }

    String text(String key, int max) {
        String v = optional(key, max);
        if (v == null) throw Problem.invalid(key);
        return v;
    }

    String choice(String key, String... options) {
        String v = text(key, 32);
        if (!List.of(options).contains(v)) throw Problem.invalid(key);
        return v;
    }

    long number(String key, long min, long max) {
        try {
            long n = Long.parseLong(get(key));
            if (n >= min && n <= max) return n;
        } catch (NumberFormatException ignored) {
        }
        throw Problem.invalid(key);
    }

    long id(String key) {
        return number(key, 1, Long.MAX_VALUE);
    }

    String phone(String key) {
        String value = text(key, 11);
        if (!value.matches("1[0-9]{10}")) throw Problem.invalid(key);
        return value;
    }

    String username() {
        String v = text("username", 32).toLowerCase(Locale.ROOT);
        if (!v.matches("[a-z0-9_]{4,32}")) throw Problem.invalid("username");
        return v;
    }

    String password(String key) {
        String v = get(key);
        if (v == null
                || v.isBlank()
                || v.length() < 8
                || v.length() > 64
                || v.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new Problem(400, "INVALID_FIELD", "密码需 8 至 64 个字符，最多 72 字节", key);
        return v;
    }

    LocalDateTime time(String key) {
        return OffsetDateTime.parse(text(key, 40))
                .atZoneSameInstant(ZoneId.of("Asia/Shanghai"))
                .toLocalDateTime();
    }

    void version(Row row) {
        if (number("version", 0, Integer.MAX_VALUE) != row.num("version")) throw Problem.conflict();
    }
}
