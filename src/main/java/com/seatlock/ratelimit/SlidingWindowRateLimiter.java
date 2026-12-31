package com.seatlock.ratelimit;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/** Sliding-window log in a Redis sorted set. Redis supplies the clock, so app instances agree. */
@Component
public class SlidingWindowRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(SlidingWindowRateLimiter.class);

    // Returns 0 if allowed, otherwise the milliseconds until a slot frees up.
    private static final DefaultRedisScript<Long> SCRIPT = new DefaultRedisScript<>("""
            local time = redis.call('TIME')
            local now = time[1] * 1000 + math.floor(time[2] / 1000)
            local window = tonumber(ARGV[1])
            redis.call('ZREMRANGEBYSCORE', KEYS[1], 0, now - window)
            if redis.call('ZCARD', KEYS[1]) < tonumber(ARGV[2]) then
                redis.call('ZADD', KEYS[1], now, ARGV[3])
                redis.call('PEXPIRE', KEYS[1], window)
                return 0
            end
            local oldest = redis.call('ZRANGE', KEYS[1], 0, 0, 'WITHSCORES')
            if not oldest[2] then
                return window
            end
            return math.max(1, tonumber(oldest[2]) + window - now)
            """, Long.class);

    private final StringRedisTemplate redis;

    public SlidingWindowRateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Allows the request if Redis is down: the seat locks still prevent double-booking. */
    public long retryAfterMillis(String subject, int limit, Duration window) {
        try {
            Long wait = redis.execute(SCRIPT, List.of("ratelimit:" + subject),
                    String.valueOf(window.toMillis()), String.valueOf(limit), UUID.randomUUID().toString());
            return wait == null ? 0 : wait;
        } catch (DataAccessException e) {
            log.warn("Rate limiter unavailable: {}", e.getMessage());
            return 0;
        }
    }
}
