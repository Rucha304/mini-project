package com.buildsync.filter;

import com.buildsync.database.DBConnection;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@WebFilter("/*")
public class AuthFilter implements Filter {

    private static final ConcurrentHashMap<Integer, Long> REVOKED_BEFORE_NANO =
            new ConcurrentHashMap<>();

    private static final long STATUS_RECHECK_INTERVAL_NS = 30_000_000_000L; // 30 seconds

    private static final Set<String> PROTECTED_PAGES = Set.of(
            "/dashboard.html",
            "/projects.html",
            "/clients.html",
            "/designs.html",
            "/estimates.html",
            "/invoices.html",
            "/payments.html",
            "/reports.html",
            "/users.html",
            "/settings.html"
    );

    private static final Set<String> PROTECTED_API_ENDPOINTS = Set.of(
            "/dashboard-data",
            "/projects-data",
            "/project-managers",
            "/clients-data",
            "/designs-data",
            "/boq-data",
            "/invoices-data",
            "/payments-data",
            "/reports-data",
            "/users-data"
    );

    private static final Set<String> PUBLIC_PATHS = Set.of(
            "",
            "/",
            "/index.html",
            "/favicon.ico"
    );

    private static final Set<String> PUBLIC_PREFIXES = Set.of(
            "/css/",
            "/js/",
            "/assets/"
    );

    /**
     * Immediately invalidates any pre-existing sessions belonging to {@code userId}
     * on their very next protected request without querying the database per request.
     */
    public static void revokeUserSessions(int userId) {
        if (userId > 0) {
            REVOKED_BEFORE_NANO.put(userId, System.nanoTime());
        }
    }

    @Override
    public void init(FilterConfig filterConfig) throws ServletException {
        // No initialization required.
    }

    @Override
    public void doFilter(ServletRequest request,
                         ServletResponse response,
                         FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        String path = normalizePath(req);

        if (isPublicResource(path, req.getMethod())) {
            chain.doFilter(request, response);
            return;
        }

        boolean isApiEndpoint = PROTECTED_API_ENDPOINTS.contains(path);
        boolean isProtectedPage = PROTECTED_PAGES.contains(path);

        if (!isApiEndpoint && !isProtectedPage) {
            chain.doFilter(request, response);
            return;
        }

        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            sendUnauthorized(req, resp, isApiEndpoint, false);
            return;
        }

        if (!isSessionUserActive(session)) {
            invalidateSessionAndClearCookie(req, resp, session);
            sendUnauthorized(req, resp, isApiEndpoint, true);
            return;
        }

        resp.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        resp.setHeader("Pragma", "no-cache");
        resp.setDateHeader("Expires", 0);

        chain.doFilter(request, response);
    }

    @Override
    public void destroy() {
        // No cleanup required.
    }

    private boolean isSessionUserActive(HttpSession session) {
        Object userIdAttr = session.getAttribute("userId");
        if (!(userIdAttr instanceof Number)) {
            return false;
        }
        int userId = ((Number) userIdAttr).intValue();

        // 1. Fast in-memory check (0 DB queries) for immediate revocation on deactivate/delete
        Long revokedAt = REVOKED_BEFORE_NANO.get(userId);
        Object authNanoAttr = session.getAttribute("authNano");
        Long authNano = (authNanoAttr instanceof Long) ? (Long) authNanoAttr : null;

        if (revokedAt != null && (authNano == null || authNano <= revokedAt)) {
            return false;
        }

        // 2. Throttled DB verification (at most once every 30s per session) to catch external DB changes
        long now = System.nanoTime();
        Object lastCheckAttr = session.getAttribute("lastStatusCheckNano");
        Long lastCheck = (lastCheckAttr instanceof Long) ? (Long) lastCheckAttr : null;

        if (lastCheck == null || (now - lastCheck) >= STATUS_RECHECK_INTERVAL_NS) {
            if (!isUserActiveInDatabase(userId)) {
                REVOKED_BEFORE_NANO.put(userId, now);
                return false;
            }
            session.setAttribute("lastStatusCheckNano", now);
        }

        return true;
    }

    private boolean isUserActiveInDatabase(int userId) {
        String sql = "SELECT status FROM users WHERE user_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && "Active".equals(rs.getString("status"));
            }
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    private void invalidateSessionAndClearCookie(HttpServletRequest req,
                                                 HttpServletResponse resp,
                                                 HttpSession session) {
        try {
            session.invalidate();
        } catch (IllegalStateException ignored) {
            // Session was already invalidated
        }

        Cookie sessionCookie = new Cookie("JSESSIONID", "");
        String contextPath = req.getContextPath();
        sessionCookie.setPath((contextPath == null || contextPath.isEmpty()) ? "/" : contextPath);
        sessionCookie.setMaxAge(0);
        sessionCookie.setHttpOnly(true);
        if (req.isSecure()) {
            sessionCookie.setSecure(true);
        }
        resp.addCookie(sessionCookie);

        resp.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        resp.setHeader("Pragma", "no-cache");
        resp.setDateHeader("Expires", 0);
    }

    private void sendUnauthorized(HttpServletRequest req,
                                  HttpServletResponse resp,
                                  boolean isApiEndpoint,
                                  boolean deactivated) throws IOException {
        if (isApiEndpoint) {
            resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            resp.setContentType("application/json");
            resp.setCharacterEncoding("UTF-8");
            String msg = deactivated
                    ? "Your account has been deactivated. Please contact an administrator."
                    : "Please log in first.";
            resp.getWriter().write("{\"error\":\"Unauthorized\",\"message\":\"" + msg + "\"}");
        } else {
            String suffix = deactivated ? "/index.html?error=inactive" : "/index.html";
            resp.sendRedirect(req.getContextPath() + suffix);
        }
    }

    private boolean isPublicResource(String normalizedPath, String method) {
        if (PUBLIC_PATHS.contains(normalizedPath)) {
            return true;
        }

        if ("/login".equals(normalizedPath) && "POST".equalsIgnoreCase(method)) {
            return true;
        }

        for (String prefix : PUBLIC_PREFIXES) {
            if (normalizedPath.startsWith(prefix)) {
                return true;
            }
        }

        return false;
    }

    private String normalizePath(HttpServletRequest req) {
        String servletPath = req.getServletPath() != null ? req.getServletPath() : "";
        String pathInfo = req.getPathInfo() != null ? req.getPathInfo() : "";
        String combined = (servletPath + pathInfo).toLowerCase(Locale.ROOT);

        if (combined.length() > 1 && combined.endsWith("/")) {
            combined = combined.substring(0, combined.length() - 1);
        }

        return combined;
    }
}
