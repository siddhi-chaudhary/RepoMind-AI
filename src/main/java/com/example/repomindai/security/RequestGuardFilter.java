package com.example.repomindai.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Caps request bodies and rate limits credential and costly endpoints per client address. */
class RequestGuardFilter extends OncePerRequestFilter {
    private static final long MAX_BODY = 64 * 1024;
    private final RateLimiter credentials = new RateLimiter(20, 60_000, System::currentTimeMillis);
    private final RateLimiter costly = new RateLimiter(30, 60_000, System::currentTimeMillis);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        // Chunked bodies have no declared length and are refused: API clients send small JSON documents.
        if (request.getContentLengthLong() > MAX_BODY || request.getHeader("Transfer-Encoding") != null) {
            reject(response, 413, "Request body is too large");
            return;
        }
        String client = request.getRemoteAddr();
        boolean credential = path.equals("/api/auth/login") || path.equals("/api/auth/register");
        boolean expensive = !request.getMethod().equals("GET") && (path.startsWith("/api/search")
                || path.startsWith("/api/conversations") || path.startsWith("/api/reviews")
                || path.startsWith("/api/repositories"));
        if ((credential && !credentials.allow(client)) || (expensive && !costly.allow(client))) {
            reject(response, 429, "Too many requests. Wait a minute and try again.");
            return;
        }
        chain.doFilter(request, response);
    }

    private static void reject(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"" + message + "\"}");
    }
}
