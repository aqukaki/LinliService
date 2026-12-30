package cn.linli;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.*;
import jakarta.servlet.http.*;

import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.web.context.request.*;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.*;

record User(long id, String role, int sessionVersion, boolean change)
        implements java.io.Serializable {
    static User me() {
        return (User)
                ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes())
                        .getRequest()
                        .getAttribute("viewer");
    }

    static User require(String... roles) {
        User u = me();
        if (u == null || !Arrays.asList(roles).contains(u.role)) throw Problem.denied();
        return u;
    }

    boolean staff() {
        return role.equals("STAFF");
    }
}

@Configuration
class Security {
    @Bean
    PasswordEncoder passwords() {
        return new BCryptPasswordEncoder();
    }

    private final ObjectMapper json;
    private final AccountMapper accounts;

    Security(ObjectMapper json, AccountMapper accounts) {
        this.json = json;
        this.accounts = accounts;
    }

    void error(
            HttpServletRequest req,
            HttpServletResponse res,
            int status,
            String code,
            String message)
            throws IOException {
        res.setStatus(status);
        res.setContentType("application/json;charset=UTF-8");
        json.writeValue(
                res.getWriter(), new Api(code, message, null, (String) req.getAttribute("trace")));
    }

    @Bean
    SecurityFilterChain chain(HttpSecurity http) throws Exception {
        var guard =
                new OncePerRequestFilter() {
                    protected void doFilterInternal(
                            HttpServletRequest req, HttpServletResponse res, FilterChain next)
                            throws ServletException, IOException {
                        req.setAttribute("trace", UUID.randomUUID().toString());
                        String tab = req.getHeader(TabSessions.HEADER);
                        HttpServletRequest request =
                                TabSessions.validKey(tab) ? TabSessions.wrap(req, tab) : req;
                        String path = request.getServletPath();
                        if (path.isEmpty()) path = request.getRequestURI();
                        if (!Set.of(
                                        "/api/v1/auth/csrf",
                                        "/api/v1/auth/login",
                                        "/api/v1/auth/register",
                                        "/api/v1/auth/captcha",
                                        "/api/v1/auth/reset",
                                        "/api/v1/auth/callback",
                                        "/api/v1/public/houses")
                                .contains(path)) {
                            var session = request.getSession(false);
                            User u = session == null ? null : (User) session.getAttribute("user");
                            Account a = u == null ? null : accounts.selectById(u.id());
                            if (a == null
                                    || !"ACTIVE".equals(a.status)
                                    || a.sessionVersion != u.sessionVersion()) {
                                if (session != null) session.invalidate();
                                error(req, res, 401, "UNAUTHENTICATED", "请重新登录");
                                return;
                            }
                            if (u.change()
                                    && !Set.of("/api/v1/auth/logout", "/api/v1/me/password")
                                            .contains(path)
                                    && !(path.equals("/api/v1/me")
                                            && req.getMethod().equals("GET"))) {
                                error(req, res, 403, "CHANGE_PASSWORD", "请先修改初始密码");
                                return;
                            }
                            if (path.startsWith("/api/v1/admin/") && !u.role().equals("ADMIN")) {
                                error(req, res, 403, "FORBIDDEN", "仅系统管理员可访问");
                                return;
                            }
                            request.setAttribute("viewer", u);
                        }
                        next.doFilter(request, res);
                    }
                };
        return http.formLogin(f -> f.disable())
                .httpBasic(f -> f.disable())
                .logout(f -> f.disable())
                .requestCache(c -> c.disable())
                .addFilterBefore(guard, CsrfFilter.class)
                .exceptionHandling(
                        e ->
                                e.accessDeniedHandler(
                                        (req, res, x) ->
                                                error(req, res, 403, "CSRF_INVALID", "页面已失效，请刷新")))
                .authorizeHttpRequests(
                        a ->
                                a.requestMatchers("/api/v1/**", "/error")
                                        .permitAll()
                                        .anyRequest()
                                        .denyAll())
                .build();
    }
}
