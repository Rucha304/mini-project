package com.buildsync.filter;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;

@WebFilter("/*")
public class AuthFilter implements Filter {

    private static final Set<String> PROTECTED_PAGES = Set.of(
            "/dashboard.html",
            "/projects.html",
            "/estimates.html",
            "/invoices.html"
    );

    private static final Set<String> PROTECTED_API_ENDPOINTS = Set.of(
            "/projects-data",
            "/clients-data",
            "/boq-data",
            "/invoices-data"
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

        if (!isAuthenticated(req)) {
            if (isApiEndpoint) {
                resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                resp.setContentType("application/json");
                resp.setCharacterEncoding("UTF-8");
                resp.getWriter().write(
                        "{\"error\":\"Unauthorized\",\"message\":\"Please log in first.\"}"
                );
            } else {
                resp.sendRedirect(req.getContextPath() + "/index.html");
            }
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

    private boolean isAuthenticated(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        return session != null && session.getAttribute("userId") != null;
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
