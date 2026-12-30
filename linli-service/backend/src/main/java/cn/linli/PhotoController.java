package cn.linli;

import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.*;

import java.awt.image.BufferedImage;
import java.io.*;
import java.time.Clock;
import java.util.*;

import javax.imageio.*;

@RestController
@RequestMapping("/api/v1/photos/{type}/{target}")
class PhotoController extends Business {
    private final JdbcTemplate jdbc;

    PhotoController(Db db, Clock clock, JdbcTemplate jdbc) {
        super(db, clock);
        this.jdbc = jdbc;
    }

    private boolean access(String type, long target, boolean write) {
        User u = viewer();
        String table =
                switch (type) {
                    case "tickets" -> "ticket";
                    case "notices" -> "notice";
                    case "activities" -> "activity";
                    case "items" -> "idle_item";
                    case "posts" -> "community_post";
                    default -> throw Problem.missing();
                };
        Row r =
                write
                        ? db.lock(table, target)
                        : db.one("select * from " + table + " where id=?", target);
        String state = r.str("status");
        boolean staff = u.staff();
        boolean editable =
                switch (type) {
                    case "tickets" -> {
                        if (!staff) r.owner("residentId", u.id());
                        yield staff ? state.equals("PROCESSING") : state.equals("PENDING");
                    }
                    case "notices" -> {
                        if (state.equals("DELETED") || (!staff && !state.equals("PUBLISHED")))
                            throw Problem.missing();
                        yield staff && !state.equals("PUBLISHED");
                    }
                    case "activities" -> {
                        if (!staff
                                && !state.equals("PUBLISHED")
                                && !(state.equals("CANCELLED")
                                        && db.count(
                                                        "select count(*) from enrollment where"
                                                            + " activity_id=? and resident_id=?",
                                                        target,
                                                        u.id())
                                                > 0)) throw Problem.missing();
                        yield staff && state.equals("DRAFT");
                    }
                    case "items", "posts" -> {
                        boolean item = type.equals("items");
                        boolean owner = r.num(item ? "ownerId" : "residentId") == u.id();
                        if (!staff
                                && !owner
                                && !state.equals(item ? "LISTED" : "OPEN")
                                && (item
                                        || !state.equals("MATCHED")
                                        || db.count(
                                                        "select count(*) from post_reply where"
                                                            + " post_id=? and resident_id=? and"
                                                            + " status='SELECTED'",
                                                        target,
                                                        u.id())
                                                == 0)) throw Problem.missing();
                        yield owner && Set.of("PENDING", "REJECTED").contains(state);
                    }
                    default -> false;
                };
        if (write && !editable) throw Problem.denied();
        return editable;
    }

    @GetMapping
    Api list(@PathVariable String type, @PathVariable long target) {
        boolean edit = access(type, target, false);
        var rows =
                db.list(
                        "select id,author_id from attachment where target_type=? and target_id=?"
                            + " order by id",
                        type,
                        target);
        for (Row r : rows) {
            r.put("mine", r.num("authorId") == User.me().id());
            r.remove("authorId");
        }
        return Api.ok(Map.of("editable", edit, "images", rows));
    }

    @GetMapping("/{id}")
    ResponseEntity<byte[]> view(
            @PathVariable String type, @PathVariable long target, @PathVariable long id) {
        access(type, target, false);
        var images =
                jdbc.query(
                        "select content from attachment where target_type=? and target_id=? and"
                            + " id=?",
                        (rs, n) -> rs.getBytes(1),
                        type,
                        target,
                        id);
        if (images.isEmpty()) throw Problem.missing();
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.noStore())
                .body(images.getFirst());
    }

    static byte[] normalize(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > 5 * 1024 * 1024) throw Problem.invalid("file");
        try (var stream =
                        new javax.imageio.stream.MemoryCacheImageInputStream(
                                file.getInputStream());
                var out = new ByteArrayOutputStream()) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw Problem.invalid("file");
            var reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                if (!Set.of("jpeg", "png")
                        .contains(reader.getFormatName().toLowerCase(Locale.ROOT)))
                    throw Problem.invalid("file");
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || (long) w * h > 20000000 || Math.max(w, h) > 10000)
                    throw Problem.invalid("file");
                var original = reader.read(0);
                double scale = Math.min(1, 1800.0 / Math.max(w, h));
                var image =
                        new BufferedImage(
                                Math.max(1, (int) (w * scale)),
                                Math.max(1, (int) (h * scale)),
                                BufferedImage.TYPE_INT_RGB);
                var g = image.createGraphics();
                try {
                    g.drawImage(
                            original,
                            0,
                            0,
                            image.getWidth(),
                            image.getHeight(),
                            java.awt.Color.WHITE,
                            null);
                } finally {
                    g.dispose();
                }
                ImageIO.write(image, "jpg", out);
                return out.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException e) {
            throw Problem.invalid("file");
        }
    }

    @PostMapping
    @Transactional
    Api upload(
            @PathVariable String type,
            @PathVariable long target,
            @RequestParam MultipartFile file) {
        access(type, target, true);
        if (db.count(
                        "select count(*) from attachment where target_type=? and target_id=? and"
                            + " author_id=?",
                        type,
                        target,
                        User.me().id())
                >= 4) throw new Problem(409, "PHOTO_LIMIT", "每人每条记录最多上传四张图片");
        long id =
                db.insert(
                        "insert into attachment(target_type,target_id,author_id,content)"
                            + " values(?,?,?,?)",
                        type,
                        target,
                        User.me().id(),
                        normalize(file));
        event("PHOTO", id, "CREATE", null, null, null);
        return Api.ok(id);
    }

    @DeleteMapping("/{id}")
    @Transactional
    Api delete(@PathVariable String type, @PathVariable long target, @PathVariable long id) {
        access(type, target, true);
        if (db.exec(
                        "delete from attachment where id=? and target_type=? and target_id=? and"
                            + " author_id=?",
                        id,
                        type,
                        target,
                        User.me().id())
                != 1) throw Problem.missing();
        event("PHOTO", id, "DELETE", null, null, null);
        return Api.ok(id);
    }
}
