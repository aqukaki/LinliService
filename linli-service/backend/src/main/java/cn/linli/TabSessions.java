package cn.linli;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpSession;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

final class TabSessions {
    static final String HEADER = "X-Tab-Session";
    private static final long TIMEOUT_MS = 30 * 60 * 1000L;
    private static final Map<String, TabSession> SESSIONS = new ConcurrentHashMap<>();

    private TabSessions() {}

    static boolean validKey(String key) {
        return key != null
                && key.length() >= 16
                && key.length() <= 64
                && key.matches("[A-Za-z0-9_-]+");
    }

    static HttpServletRequest wrap(HttpServletRequest req, String key) {
        return new HttpServletRequestWrapper(req) {
            @Override
            public HttpSession getSession(boolean create) {
                return resolve(key, create, getServletContext());
            }

            @Override
            public HttpSession getSession() {
                return getSession(true);
            }

            @Override
            public String getRequestedSessionId() {
                TabSession s = SESSIONS.get(key);
                return s != null && s.alive() ? s.getId() : null;
            }

            @Override
            public boolean isRequestedSessionIdValid() {
                TabSession s = SESSIONS.get(key);
                return s != null && s.alive();
            }

            @Override
            public boolean isRequestedSessionIdFromCookie() {
                return false;
            }

            @Override
            public boolean isRequestedSessionIdFromURL() {
                return false;
            }
        };
    }

    private static TabSession resolve(String key, boolean create, ServletContext context) {
        long now = System.currentTimeMillis();
        if (!create) {
            TabSession s = SESSIONS.get(key);
            if (s == null) return null;
            if (!s.alive(now)) {
                SESSIONS.remove(key, s);
                return null;
            }
            s.touch(now);
            return s;
        }
        if (SESSIONS.size() > 512) SESSIONS.values().removeIf(s -> !s.alive(now));
        return SESSIONS.compute(
                key,
                (k, old) -> {
                    if (old != null && old.alive(now)) {
                        old.touch(now);
                        return old;
                    }
                    return new TabSession(k, context);
                });
    }

    static void remove(String key, TabSession session) {
        SESSIONS.remove(key, session);
    }

    static final class TabSession implements HttpSession {
        private final String id;
        private final ServletContext context;
        private final Map<String, Object> attributes = new ConcurrentHashMap<>();
        private final long created = System.currentTimeMillis();
        private volatile long accessed = created;
        private volatile int maxInactive = (int) (TIMEOUT_MS / 1000);
        private volatile boolean valid = true;

        TabSession(String id, ServletContext context) {
            this.id = id;
            this.context = context;
        }

        boolean alive(long now) {
            return valid && now - accessed <= maxInactive * 1000L;
        }

        boolean alive() {
            return alive(System.currentTimeMillis());
        }

        void touch(long now) {
            accessed = now;
        }

        private void ensureValid() {
            if (!valid) throw new IllegalStateException("Session already invalidated");
        }

        @Override
        public long getCreationTime() {
            ensureValid();
            return created;
        }

        @Override
        public String getId() {
            return id;
        }

        @Override
        public long getLastAccessedTime() {
            ensureValid();
            return accessed;
        }

        @Override
        public ServletContext getServletContext() {
            return context;
        }

        @Override
        public void setMaxInactiveInterval(int interval) {
            maxInactive = interval;
        }

        @Override
        public int getMaxInactiveInterval() {
            return maxInactive;
        }

        @Override
        public Object getAttribute(String name) {
            ensureValid();
            return attributes.get(name);
        }

        @Override
        public Enumeration<String> getAttributeNames() {
            ensureValid();
            return Collections.enumeration(attributes.keySet());
        }

        @Override
        public void setAttribute(String name, Object value) {
            ensureValid();
            if (value == null) attributes.remove(name);
            else attributes.put(name, value);
        }

        @Override
        public void removeAttribute(String name) {
            ensureValid();
            attributes.remove(name);
        }

        @Override
        public void invalidate() {
            ensureValid();
            valid = false;
            attributes.clear();
            TabSessions.remove(id, this);
        }

        @Override
        public boolean isNew() {
            return false;
        }
    }
}
