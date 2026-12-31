package com.seatlock.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

/** Limits POST /bookings/hold per client IP and per userId. */
@Component
public class HoldRateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_BODY_BYTES = 4096;

    private final SlidingWindowRateLimiter limiter;
    private final ObjectMapper mapper;
    private final Duration window;
    private final int ipLimit;
    private final int userLimit;

    public HoldRateLimitFilter(SlidingWindowRateLimiter limiter, ObjectMapper mapper,
                               @Value("${seatlock.rate-limit.window:PT10S}") Duration window,
                               @Value("${seatlock.rate-limit.ip-limit:20}") int ipLimit,
                               @Value("${seatlock.rate-limit.user-limit:5}") int userLimit) {
        this.limiter = limiter;
        this.mapper = mapper;
        this.window = window;
        this.ipLimit = ipLimit;
        this.userLimit = userLimit;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equals(request.getMethod())
                && "/bookings/hold".equals(UrlPathHelper.defaultInstance.getPathWithinApplication(request)));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // The IP is checked first, so inventing new user ids does not get around it.
        long wait = limiter.retryAfterMillis("ip:" + request.getRemoteAddr(), ipLimit, window);
        if (wait > 0) {
            reject(response, wait);
            return;
        }
        byte[] body = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            response.sendError(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            return;
        }
        String userId = userId(body);
        if (!userId.isBlank()) {
            wait = limiter.retryAfterMillis("user:" + userId, userLimit, window);
            if (wait > 0) {
                reject(response, wait);
                return;
            }
        }
        chain.doFilter(new CachedBodyRequest(request, body), response);
    }

    private String userId(byte[] body) {
        try {
            return mapper.readTree(body).path("userId").asText("");
        } catch (IOException e) {
            return ""; // The controller rejects malformed JSON with 400.
        }
    }

    private void reject(HttpServletResponse response, long waitMillis) throws IOException {
        response.setStatus(429);
        response.setHeader("Retry-After", String.valueOf((waitMillis + 999) / 1000));
        response.setContentType("application/problem+json");
        response.getWriter().write("{\"title\":\"Too Many Requests\",\"status\":429}");
    }
}
