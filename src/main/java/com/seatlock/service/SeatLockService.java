package com.seatlock.service;

import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

/**
 * Layer 1: a short Redis lock that rejects spikes before they reach Postgres.
 * If Redis is unavailable it lets requests through; the Postgres row lock still protects the seat.
 */
@Service
public class SeatLockService {

    private static final Logger log = LoggerFactory.getLogger(SeatLockService.class);
    private static final Duration LOCK_TTL = Duration.ofMillis(5000);

    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate redis;

    public SeatLockService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public boolean tryAcquire(Long seatId, String requestId) {
        try {
            return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key(seatId), requestId, LOCK_TTL));
        } catch (DataAccessException e) {
            log.warn("Redis unavailable, relying on the database lock: {}", e.getMessage());
            return true;
        }
    }

    /** Returns the current holder's requestId, or null if unlocked or Redis is unavailable. */
    public String holder(Long seatId) {
        try {
            return redis.opsForValue().get(key(seatId));
        } catch (DataAccessException e) {
            return null;
        }
    }

    public void release(Long seatId, String requestId) {
        try {
            redis.execute(RELEASE, List.of(key(seatId)), requestId);
        } catch (DataAccessException e) {
            log.warn("Could not release lock for seat {}; it expires by itself", seatId);
        }
    }

    private String key(Long seatId) {
        return "seat:" + seatId + ":lock";
    }
}
