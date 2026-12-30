package cn.linli;

import jakarta.servlet.http.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
class RecoveryController extends Business {
  private final SecureRandom random = new SecureRandom();
  private final PasswordEncoder passwords;
  private final String dummy;
  private final ConcurrentHashMap<String, Window> limits = new ConcurrentHashMap<>();

  record Window(long until, int count) {}

  record Challenge(String answer, long until, java.util.concurrent.atomic.AtomicBoolean used)
      implements Serializable {}

  RecoveryController(Db db, Clock clock, PasswordEncoder passwords) {
    super(db, clock);
    this.passwords = passwords;
    dummy = passwords.encode(token());
  }

  private String token() {
    byte[] bytes = new byte[18];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private void limit(String key, int max) {
    long t = clock.millis();
    limits.entrySet().removeIf(e -> e.getValue().until() <= t);
    Window w =
        limits.compute(
            key,
            (k, v) -> v == null ? new Window(t + 60000, 1) : new Window(v.until(), v.count() + 1));
    if (w.count() > max) throw new Problem(429, "RATE_LIMIT", "请求过于频繁，请一分钟后重试");
  }

  @PostMapping("/auth/captcha")
  Api captcha(HttpServletRequest req) throws IOException {
    limit("image:" + req.getRemoteAddr(), 40);
    StringBuilder digits = new StringBuilder();
    var image = new BufferedImage(176, 56, BufferedImage.TYPE_INT_RGB);
    var g = image.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setColor(new Color(231, 245, 255));
      g.fillRect(0, 0, 176, 56);
      g.setColor(new Color(162, 196, 218));
      for (int i = 0; i < 12; i++)
        g.drawLine(
            random.nextInt(176), random.nextInt(56), random.nextInt(176), random.nextInt(56));
      g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 34));
      for (int i = 0; i < 5; i++) {
        int n = random.nextInt(10);
        digits.append(n);
        g.setColor(new Color(15, 55 + random.nextInt(60), 115 + random.nextInt(45)));
        g.drawString("" + n, 12 + 31 * i, 36 + random.nextInt(10));
      }
    } finally {
      g.dispose();
    }
    var out = new ByteArrayOutputStream();
    ImageIO.write(image, "png", out);
    req.getSession()
        .setAttribute(
            "challenge",
            new Challenge(
                digits.toString(),
                clock.millis() + 120000,
                new java.util.concurrent.atomic.AtomicBoolean()));
    return Api.ok("data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray()));
  }

  void enroll(long id, int version, HttpServletRequest req, HttpServletResponse res) {
    Row user = db.lock("sys_user", id);
    if (user.num("sessionVersion") != version) throw Problem.conflict();
    String secret = token();
    db.exec("delete from recovery_device where user_id=?", id);
    db.exec(
        "insert into recovery_device(user_id,token_hash,expires_at,session_version)"
            + " values(?,?,?,?)",
        id,
        passwords.encode(secret),
        now().plusDays(30),
        version);
    Cookie cookie = new Cookie("LINLI_RECOVERY", secret);
    cookie.setHttpOnly(true);
    cookie.setSecure(req.isSecure());
    cookie.setAttribute("SameSite", "Strict");
    cookie.setPath("/api/v1/auth/reset");
    cookie.setMaxAge(30 * 86400);
    res.addCookie(cookie);
  }

  void clear(long id) {
    db.exec("delete from recovery_device where user_id=?", id);
    db.exec("delete from recovery_callback where user_id=?", id);
    db.exec("delete from recovery_code where user_id=?", id);
  }

  @PostMapping("/me/recovery")
  @Transactional
  Api issue(@RequestBody Input in) {
    var actor = User.me();
    boolean assisted = in.containsKey("userId");
    long id = assisted ? in.id("userId") : actor.id();
    if (assisted) {
      User.require("ADMIN");
      if (id == actor.id()) throw Problem.denied();
    }
    limit("issue:" + actor.id(), 10);
    Row self = db.one("select password_hash from sys_user where id=?", actor.id());
    if (!passwords.matches(in.password("password"), self.str("passwordHash")))
      throw new Problem(400, "PASSWORD", "当前密码不正确");
    Row target = db.lock("sys_user", id);
    target.status("ACTIVE");
    String code = token();
    if (assisted) db.exec("delete from recovery_callback where user_id=?", id);
    db.exec("delete from recovery_code where user_id=?", id);
    db.exec(
        "insert into recovery_code(user_id,code_hash,expires_at,session_version)"
            + " values(?,?,?,?)",
        id,
        passwords.encode(code),
        assisted ? now().plusMinutes(15) : now().plusDays(180),
        target.num("sessionVersion"));
    event("ACCOUNT", id, assisted ? "ASSIST_RECOVERY" : "ISSUE_RECOVERY", null, null, null);
    return Api.ok(code);
  }

  private void verifyImage(Input in, HttpServletRequest req) {
    HttpSession session = req.getSession();
    Challenge challenge = (Challenge) session.getAttribute("challenge");
    if (challenge == null
        || challenge.used().getAndSet(true)
        || challenge.until() <= clock.millis()
        || !challenge.answer().equals(in.get("captcha")))
      throw new Problem(400, "CAPTCHA", "图片验证码错误或已失效，请重新填写");
  }

  @PostMapping("/auth/callback")
  @Transactional
  Api callback(@RequestBody Input in, HttpServletRequest req) {
    limit("callback:" + req.getRemoteAddr(), 6);
    verifyImage(in, req);
    String username = in.username();
    limit("callback-user:" + username, 3);
    Row user =
        db.find(
            "select id,session_version from sys_user where username=? and phone=? and"
                + " status='ACTIVE' for update",
            username,
            in.phone("phone"));
    if (user != null) {
      db.exec(
          "delete from recovery_callback where user_id=? and (session_version<>? or"
              + " requested_at<?)",
          user.id(),
          user.num("sessionVersion"),
          now().minusDays(3));
      if (db.find("select user_id from recovery_callback where user_id=?", user.id()) == null)
        db.exec(
            "insert into recovery_callback(user_id,requested_at,session_version) values(?,?,?)",
            user.id(),
            now(),
            user.num("sessionVersion"));
    }
    return Api.ok(null);
  }

  @GetMapping("/admin/recovery-callbacks")
  Api requests() {
    User.require("ADMIN");
    return Api.ok(
        db.list(
            """
            select u.id,u.name,u.username,u.phone,c.requested_at from recovery_callback c
            join sys_user u on u.id=c.user_id and u.session_version=c.session_version
            where u.status='ACTIVE' and c.requested_at>=? order by c.requested_at
            """,
            now().minusDays(3)));
  }

  @PostMapping("/admin/recovery-callbacks/{id}/close")
  @Transactional
  Api close(@PathVariable long id) {
    User.require("ADMIN");
    db.exec("delete from recovery_callback where user_id=?", id);
    return Api.ok(null);
  }

  @PostMapping("/auth/reset")
  @Transactional
  Api reset(
      @RequestBody Input in,
      HttpServletRequest req,
      @CookieValue(name = "LINLI_RECOVERY", defaultValue = "") String deviceToken) {
    limit("reset:" + req.getRemoteAddr(), 12);
    verifyImage(in, req);
    boolean device = "device".equals(in.get("method"));
    String username = in.username(),
        code = device ? deviceToken : in.text("code", 64),
        password = in.password("newPassword");
    limit("user:" + username, 6);
    Row user =
        db.find(
            "select id,status,role_id,password_hash,session_version from sys_user where"
                + " username=? for update",
            username);
    Row saved =
        user == null
            ? null
            : db.find(
                device
                    ? "select token_hash as code_hash,expires_at,session_version from"
                          + " recovery_device where user_id=? for update"
                    : "select * from recovery_code where user_id=? for update",
                user.id());
    if (!passwords.matches(code, saved == null ? dummy : saved.str("codeHash"))
        || saved == null
        || (device && user.num("roleId") != 1)
        || !("ACTIVE".equals(user.str("status"))
            || (device && "PENDING".equals(user.str("status"))))
        || saved.num("sessionVersion") != user.num("sessionVersion")
        || !now().isBefore(saved.time("expiresAt")))
      throw new Problem(
          400, "RECOVERY", device ? "登录名不匹配或本机授权已失效，请使用恢复码或申请回电" : "登录名或恢复码无效，请核对或重新申请");
    if (passwords.matches(password, user.str("passwordHash")))
      throw new Problem(400, "PASSWORD", "新密码不能与原密码相同");
    clear(user.id());
    db.exec(
        "update sys_user set"
            + " password_hash=?,must_change_password=false,version=version+1,session_version=session_version+1"
            + " where id=?",
        passwords.encode(password),
        user.id());
    req.getSession().invalidate();
    return Api.ok(null);
  }
}
