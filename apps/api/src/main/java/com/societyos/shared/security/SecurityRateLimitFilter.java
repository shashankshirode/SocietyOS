package com.societyos.shared.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Sliding-window anti-abuse rate limiter protecting authentication, OTP, and public registration endpoints.
 */
@Component
public class SecurityRateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_SECONDS = 60L;
    private static final int AUTH_MAX_REQUESTS_PER_WINDOW = 60;
    private static final int PUBLIC_REG_MAX_REQUESTS_PER_WINDOW = 20;

    private final ObjectMapper objectMapper;
    private final boolean testProfileActive;
    private final ConcurrentHashMap<String, WindowCounter> counters = new ConcurrentHashMap<>();

    public SecurityRateLimitFilter(ObjectMapper objectMapper, Environment environment) {
        this.objectMapper = objectMapper;
        this.testProfileActive = environment != null && environment.acceptsProfiles(Profiles.of("test"));
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String path = request.getRequestURI();
        int limit = resolveLimit(path);
        if (limit <= 0) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientKey = resolveClientIp(request) + "::" + bucketFor(path);
        long nowEpochSec = Instant.now().getEpochSecond();
        WindowCounter counter = counters.compute(clientKey, (_, existing) -> {
            if (existing == null || nowEpochSec - existing.windowStartSec >= WINDOW_SECONDS) {
                return new WindowCounter(nowEpochSec, new AtomicInteger(1));
            }
            existing.count.incrementAndGet();
            return existing;
        });

        int currentCount = counter.count.get();
        if (!testProfileActive && currentCount > limit) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setHeader("Retry-After", String.valueOf(WINDOW_SECONDS));
            var err = ApiResponse.error(
                ApiResponse.ApiError.of("RATE_LIMIT_EXCEEDED", "Too many sensitive security requests. Please retry shortly."),
                ApiConstants.extractTraceId(request)
            );
            response.getWriter().write(objectMapper.writeValueAsString(err));
            return;
        }

        if (counters.size() > 5000) {
            counters.entrySet().removeIf(e -> nowEpochSec - e.getValue().windowStartSec >= WINDOW_SECONDS);
        }

        filterChain.doFilter(request, response);
    }

    private static int resolveLimit(String path) {
        if (path == null) {
            return 0;
        }
        if (path.startsWith("/api/v1/auth/otp/") || "/api/v1/auth/login".equals(path)) {
            return AUTH_MAX_REQUESTS_PER_WINDOW;
        }
        if ("/api/v1/public/societies/register-request".equals(path)) {
            return PUBLIC_REG_MAX_REQUESTS_PER_WINDOW;
        }
        return 0;
    }

    private static String bucketFor(String path) {
        return path.startsWith("/api/v1/auth/") ? "AUTH" : "PUBLIC_REG";
    }

    private static String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        String remote = request.getRemoteAddr();
        return remote != null ? remote : "unknown";
    }

    private static final class WindowCounter {
        private final long windowStartSec;
        private final AtomicInteger count;

        private WindowCounter(long windowStartSec, AtomicInteger count) {
            this.windowStartSec = windowStartSec;
            this.count = count;
        }
    }
}
